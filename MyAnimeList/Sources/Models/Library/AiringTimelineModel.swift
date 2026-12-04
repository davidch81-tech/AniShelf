//
//  AiringTimelineModel.swift
//  AniShelf
//
//  Created by DeepSeek Harness on behalf of Samuel He on 2026/12/2.
//

import DataProvider
import Foundation
import Observation

@MainActor
@Observable
final class AiringTimelineModel {
    enum Phase: Equatable {
        case idle
        case loading
        case loaded
        case failed(String)
    }

    private(set) var phase: Phase = .idle
    private(set) var items: [AiringTimelineItem] = []
    private(set) var lastRefreshedAt: Date?

    @ObservationIgnored private let store: LibraryStore
    @ObservationIgnored private let eligibilityChecker = TMDbBroadcastEligibilityChecker()
    @ObservationIgnored private let resolver: TVMazeResolver
    @ObservationIgnored private var loadTask: Task<Void, Never>?
    @ObservationIgnored private let calendar: Calendar

    init(store: LibraryStore) {
        self.store = store
        self.resolver = TVMazeResolver()
        self.calendar = .autoupdatingCurrent
    }

    var days: [AiringTimelineDay] {
        items.timelineDays(calendar: calendar)
    }

    func refresh(historyDays: Int, now: Date = .now) {
        loadTask?.cancel()
        let historyDays = max(0, min(7, historyDays))
        phase = .loading

        #if DEBUG || LIBRARY_FIXTURES
            if LibraryFixture.active != nil {
                items = AiringTimelineDemo.items(
                    entries: store.library,
                    historyDays: historyDays,
                    now: now,
                    calendar: calendar
                )
                phase = .loaded
                lastRefreshedAt = now
                return
            }
        #endif

        loadTask = Task { [weak self] in
            guard let self else { return }
            do {
                let loaded = try await loadLiveTimeline(historyDays: historyDays, now: now)
                try Task.checkCancellation()
                items = loaded
                phase = .loaded
                lastRefreshedAt = .now
            } catch is CancellationError {
                return
            } catch {
                items = []
                phase = .failed(error.localizedDescription)
                lastRefreshedAt = .now
            }
        }
    }

    func cancel() {
        loadTask?.cancel()
        loadTask = nil
    }

    /// Loads the timeline without starting a detached refresh task, for widget and
    /// background prefetching. The panel can adopt the result and skip a second request.
    func refreshAndWait(historyDays: Int, now: Date = .now) async {
        loadTask?.cancel()
        loadTask = nil
        let historyDays = max(0, min(7, historyDays))
        phase = .loading

        #if DEBUG || LIBRARY_FIXTURES
            if LibraryFixture.active != nil {
                items = AiringTimelineDemo.items(
                    entries: store.library,
                    historyDays: historyDays,
                    now: now,
                    calendar: calendar
                )
                phase = .loaded
                lastRefreshedAt = now
                return
            }
        #endif

        do {
            let loaded = try await loadLiveTimeline(historyDays: historyDays, now: now)
            try Task.checkCancellation()
            items = loaded
            phase = .loaded
            lastRefreshedAt = .now
        } catch is CancellationError {
            return
        } catch {
            items = []
            phase = .failed(error.localizedDescription)
            lastRefreshedAt = .now
        }
    }

    /// Adopts a prefetched timeline so presenting the panel does not repeat the request.
    func adoptCached(items: [AiringTimelineItem], refreshedAt: Date) {
        loadTask?.cancel()
        loadTask = nil
        self.items = items
        self.lastRefreshedAt = refreshedAt
        self.phase = .loaded
    }

    // MARK: - Live loading

    private func loadLiveTimeline(historyDays: Int, now: Date) async throws -> [AiringTimelineItem] {
        let today = calendar.startOfDay(for: now)
        let upcomingEnd = calendar.date(byAdding: .day, value: 7, to: today) ?? today
        let historyStart = calendar.date(byAdding: .day, value: -historyDays, to: today)

        let candidates = libraryCandidates()
        var result: [AiringTimelineItem] = []
        var seenSeries: Set<Int> = []

        for entry in candidates {
            try Task.checkCancellation()
            guard let seriesID = seriesID(for: entry), seenSeries.insert(seriesID).inserted else {
                continue
            }

            do {
                let eligibility = try await eligibilityChecker.checkWithDetails(
                    entryType: entry.type,
                    tmdbSeriesID: seriesID,
                    now: now,
                    calendar: calendar
                )
                guard case .eligible(let externalIDs, let evidence) = eligibility.result else {
                    continue
                }

                var show: TVMazeShow?
                if case .resolved(let resolved) = try await resolver.resolve(
                    entryType: entry.type,
                    tmdbID: entry.tmdbID,
                    externalIDs: externalIDs
                ) {
                    show = resolved
                }

                let tmdbNext = eligibility.details?.schedule.nextEpisode
                let tvNext = show?.nextEpisodeAiring
                let expectedDate = tmdbNext?.airDate.flatMap { localNoon(for: $0) }
                let exactDate = tvNext?.airStamp
                let airDate = exactDate ?? expectedDate

                let seasonNumber =
                    tmdbNext?.seasonNumber
                    ?? tvNext?.seasonNumber
                    ?? latestSeasonNumber(for: entry)

                let episodes = await seasonEpisodes(
                    seriesID: seriesID,
                    seasonNumber: seasonNumber
                )

                if let airDate, airDate >= today, airDate < upcomingEnd {
                    let content = upcomingContent(
                        in: episodes,
                        tmdbEpisodeNumber: tmdbNext?.episodeNumber,
                        tvMazeEpisodeNumber: tvNext?.episodeNumber,
                        airDate: airDate
                    )
                    let resolvedContent = await localizedFallbackContent(
                        content,
                        seriesID: seriesID,
                        seasonNumber: seasonNumber,
                        entry: entry
                    )
                    let source: AiringTimelineSource =
                        exactDate != nil ? .tvMaze : .tmdbExpected
                    result.append(
                        AiringTimelineItem(
                            id: "next-\(entry.libraryIdentity.rawID)",
                            entry: entry,
                            identity: entry.libraryIdentity,
                            displayTitle: entry.displayName,
                            seasonNumber: seasonNumber,
                            // The content lookup may fall back to TVMaze's episode number or
                            // the matching air date. Keep the card's episode number in sync
                            // with the episode whose title/overview it actually displays.
                            episodeNumber:
                                resolvedContent?.episodeNumber
                                ?? tmdbNext?.episodeNumber
                                ?? tvNext?.episodeNumber,
                            airDate: airDate,
                            source: source,
                            content: resolvedContent?.content,
                            show: show,
                            isHistory: false
                        )
                    )
                }

                if historyDays > 0, let historyStart {
                    for episode in episodes {
                        guard
                            let episodeDate = episode.airDate.flatMap({ localNoon(for: $0) }),
                            episodeDate >= historyStart,
                            episodeDate < today,
                            episodeDate < (calendar.date(byAdding: .day, value: 1, to: episodeDate) ?? episodeDate)
                        else { continue }

                        result.append(
                            AiringTimelineItem(
                                id: "history-\(entry.libraryIdentity.rawID)-\(episode.episodeNumber)",
                                entry: entry,
                                identity: entry.libraryIdentity,
                                displayTitle: entry.displayName,
                                seasonNumber: episode.seasonNumber,
                                episodeNumber: episode.episodeNumber,
                                airDate: episodeDate,
                                source: .history,
                                content: content(from: episode, language: store.language.rawValue),
                                show: show,
                                isHistory: true
                            )
                        )
                    }
                }
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                // One show failing should not hide the rest of the timeline.
                continue
            }
        }

        return result.sorted { lhs, rhs in
            if lhs.airDate != rhs.airDate { return lhs.airDate < rhs.airDate }
            return lhs.displayTitle.localizedStandardCompare(rhs.displayTitle) == .orderedAscending
        }
    }

    private func libraryCandidates() -> [AnimeEntry] {
        let entries = store.library.filter { $0.type != .movie }
        return Array(
            entries
                .sorted { lhs, rhs in
                    let lhsRank = watchRank(lhs.watchStatus)
                    let rhsRank = watchRank(rhs.watchStatus)
                    if lhsRank != rhsRank { return lhsRank < rhsRank }
                    return lhs.name.localizedStandardCompare(rhs.name) == .orderedAscending
                }
                .prefix(16)
        )
    }

    private func seasonEpisodes(
        seriesID: Int,
        seasonNumber: Int?
    ) async -> [AiringTimelineEpisode] {
        guard let seasonNumber else { return [] }
        return
            (try? await store.infoFetcher.airingTimelineEpisodes(
                parentSeriesID: seriesID,
                seasonNumber: seasonNumber,
                language: store.language
            )) ?? []
    }

    private func upcomingContent(
        in episodes: [AiringTimelineEpisode],
        tmdbEpisodeNumber: Int?,
        tvMazeEpisodeNumber: Int?,
        airDate: Date
    ) -> EpisodeContentSelection? {
        let episode =
            episodes.first { $0.episodeNumber == tmdbEpisodeNumber }
            ?? episodes.first { $0.episodeNumber == tvMazeEpisodeNumber }
            ?? episodes.first {
                guard let episodeDate = $0.airDate, let local = localNoon(for: episodeDate) else {
                    return false
                }
                return calendar.isDate(local, inSameDayAs: airDate)
            }

        guard let episode else { return nil }
        return EpisodeContentSelection(
            episodeNumber: episode.episodeNumber,
            content: content(from: episode, language: store.language.rawValue)
        )
    }

    private func localizedFallbackContent(
        _ selection: EpisodeContentSelection?,
        seriesID: Int,
        seasonNumber: Int?,
        entry: AnimeEntry
    ) async -> EpisodeContentSelection? {
        guard let selection, let seasonNumber else { return selection }
        let localized = selection.content
        let hasLocalizedTitle =
            localized.title?.isEmpty == false
            && !AiringTimelineContent.isGenericEpisodeTitle(localized.title)
        let hasLocalizedOverview = localized.overview?.isEmpty == false
        guard !hasLocalizedTitle || !hasLocalizedOverview else {
            return selection
        }
        guard
            let originalCode = entry.originalLanguageCode,
            let originalLanguage = Language(rawValue: originalCode),
            originalLanguage != store.language,
            let originalEpisodes = try? await store.infoFetcher.airingTimelineEpisodes(
                parentSeriesID: seriesID,
                seasonNumber: seasonNumber,
                language: originalLanguage
            ),
            let original = originalEpisodes.first(where: {
                $0.episodeNumber == selection.episodeNumber
            })
        else { return selection }

        let originalContent = content(from: original, language: originalLanguage.rawValue)
        return EpisodeContentSelection(
            episodeNumber: selection.episodeNumber,
            content: AiringTimelineContent(
                title: hasLocalizedTitle ? localized.title : originalContent.title,
                overview: hasLocalizedOverview ? localized.overview : originalContent.overview,
                stillPath: localized.stillPath ?? originalContent.stillPath,
                languageCode:
                    hasLocalizedTitle || hasLocalizedOverview
                    ? localized.languageCode
                    : originalContent.languageCode,
                titleLanguageCode:
                    hasLocalizedTitle
                    ? localized.titleLanguageCode
                    : originalContent.titleLanguageCode,
                overviewLanguageCode:
                    hasLocalizedOverview
                    ? localized.overviewLanguageCode
                    : originalContent.overviewLanguageCode
            )
        )
    }

    private func content(
        from episode: AiringTimelineEpisode,
        language: String
    ) -> AiringTimelineContent {
        AiringTimelineContent(
            title: episode.title.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty,
            overview: episode.overview?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty,
            stillPath: episode.stillPath,
            languageCode: language
        )
    }

    private func latestSeasonNumber(for entry: AnimeEntry) -> Int? {
        entry.detail?.seasons.map(\.seasonNumber).max()
    }

    private func localNoon(for calendarDate: TMDbCalendarDate) -> Date? {
        var components = DateComponents()
        components.calendar = calendar
        components.timeZone = calendar.timeZone
        components.year = calendarDate.year
        components.month = calendarDate.month
        components.day = calendarDate.day
        components.hour = 12
        components.minute = 0
        return calendar.date(from: components)
    }

    private func localNoon(for date: Date) -> Date? {
        let components = calendar.dateComponents([.year, .month, .day], from: date)
        return calendar.date(from: components).map {
            calendar.date(bySettingHour: 12, minute: 0, second: 0, of: $0) ?? $0
        }
    }

    private func seriesID(for entry: AnimeEntry) -> Int? {
        switch entry.type {
        case .series:
            entry.tmdbID
        case .season(_, let parentSeriesID):
            parentSeriesID
        case .movie:
            nil
        }
    }

    private func watchRank(_ status: AnimeEntry.WatchStatus) -> Int {
        switch status {
        case .watching: 0
        case .planToWatch: 1
        case .watched: 2
        case .dropped: 3
        }
    }

    private struct EpisodeContentSelection {
        let episodeNumber: Int
        let content: AiringTimelineContent
    }
}
