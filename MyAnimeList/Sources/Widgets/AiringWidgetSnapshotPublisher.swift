//
//  AiringWidgetSnapshotPublisher.swift
//  AniShelf
//

import DataProvider
import Foundation
import WidgetKit
import os

@MainActor
enum AiringWidgetSnapshotPublisher {
    private static let logger = Logger(
        subsystem: .bundleIdentifier,
        category: "AiringWidgetSnapshot"
    )

    static func publish(
        items: [AiringTimelineItem],
        entries: [AnimeEntry],
        folders: [AiringWidgetFolder]
    ) {
        let snapshot = makeSnapshot(items: items, entries: entries, folders: folders)
        guard !snapshot.upcoming.isEmpty || !snapshot.random.isEmpty else { return }

        do {
            try AiringWidgetStorage.save(snapshot)
            prewarmImages(for: snapshot)
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            logger.error("Unable to publish widget snapshot: \(error.localizedDescription, privacy: .public)")
        }
    }

    /// Publish random library content even before the timeline has been opened.
    ///
    /// Keeps the last known upcoming list so launching the app cannot blank the widget.
    static func publishLibraryOnly(
        entries: [AnimeEntry],
        folders: [AiringWidgetFolder]
    ) {
        guard !entries.isEmpty || !folders.isEmpty else { return }
        let previous = AiringWidgetStorage.load()
        let snapshot = AiringWidgetSnapshot(
            version: AiringWidgetSnapshot.versionNumber,
            generatedAt: .now,
            upcoming: previous?.upcoming ?? [],
            random: randomItems(for: entries),
            folders: folders
        )
        do {
            try AiringWidgetStorage.save(snapshot)
            prewarmImages(for: snapshot)
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            logger.error("Unable to publish library widget snapshot: \(error.localizedDescription, privacy: .public)")
        }
    }

    private static func makeSnapshot(
        items: [AiringTimelineItem],
        entries: [AnimeEntry],
        folders: [AiringWidgetFolder]
    ) -> AiringWidgetSnapshot {
        let now = Date()
        let startOfToday = Calendar.autoupdatingCurrent.startOfDay(for: now)
        let orderedUpcoming =
            items
            .filter { !$0.isHistory && $0.airDate >= startOfToday }
            .sorted { $0.airDate < $1.airDate }
            .prefix(12)

        let upcoming = orderedUpcoming.map { item in
            AiringWidgetUpcoming(
                id: item.id,
                seriesTitle: item.displayTitle,
                episodeTitle: episodeTitle(for: item),
                episodeCode: episodeCode(for: item),
                airDate: item.airDate,
                stillURL: stillURL(for: item),
                posterURL: item.entry.posterImage(.posterFull)?.url,
                synopsis: normalized(item.content?.overview) ?? normalized(item.entry.displayOverview),
                sourceText: sourceText(for: item.source),
                isExpected: item.isExpected,
                entryIdentityRawID: item.identity.rawID,
                seasonNumber: item.seasonNumber,
                episodeNumber: item.episodeNumber
            )
        }

        return AiringWidgetSnapshot(
            version: AiringWidgetSnapshot.versionNumber,
            generatedAt: now,
            upcoming: Array(upcoming),
            random: randomItems(for: entries),
            folders: folders
        )
    }

    private static func prewarmImages(for snapshot: AiringWidgetSnapshot) {
        let slot = Int(Date().timeIntervalSince1970 / 1_800)
        let randomIndex = snapshot.random.isEmpty ? 0 : abs(slot) % snapshot.random.count
        let randomItem = snapshot.random.isEmpty ? nil : snapshot.random[randomIndex]
        let urls = Set(
            [
                snapshot.upcoming.first?.stillURL,
                snapshot.upcoming.first?.posterURL,
                randomItem?.posterURL,
                randomItem?.backdropURL
            ].compactMap { $0 }
        )
        guard !urls.isEmpty else { return }

        Task.detached(priority: .utility) {
            await withTaskGroup(of: (URL, Data?).self) { group in
                for url in urls {
                    group.addTask {
                        (url, await AiringWidgetImageCache.download(url))
                    }
                }
                for await (url, data) in group {
                    if let data {
                        AiringWidgetImageCache.save(data, for: url)
                    }
                }
            }
            await MainActor.run {
                WidgetCenter.shared.reloadAllTimelines()
            }
        }
    }

    private static func randomItems(for entries: [AnimeEntry]) -> [AiringWidgetRandom] {
        entries
            .filter { !$0.isDeleted }
            .map { entry in
                AiringWidgetRandom(
                    id: entry.libraryIdentity.rawID,
                    title: entry.displayName,
                    metadata: metadata(for: entry),
                    overview: normalized(entry.displayOverview) ?? "",
                    posterURL: entry.posterImage(.posterThumbnail)?.url,
                    backdropURL: entry.backdropImage?.url,
                    categoryIDs: entry.categoryIDs,
                    watchStatus: watchStatusString(entry.watchStatus),
                    isFavorite: entry.favorite
                )
            }
    }

    private static func episodeTitle(for item: AiringTimelineItem) -> String {
        let label =
            item.episodeNumber.map { String(localized: "Episode \($0)") }
            ?? String(localized: "Episode")
        guard let title = normalized(item.content?.title) else { return label }
        if AiringTimelineContent.isGenericEpisodeTitle(title) {
            return label
        }
        return title
    }

    private static func episodeCode(for item: AiringTimelineItem) -> String {
        guard let episodeNumber = item.episodeNumber else { return "" }
        return String(format: "S%02dE%02d", item.seasonNumber ?? 1, episodeNumber)
    }

    private static func stillURL(for item: AiringTimelineItem) -> URL? {
        if let path = normalized(item.content?.stillPath) {
            return TMDbImage(path: path, variant: .still)?.url
        }
        return nil
    }

    private static func sourceText(for source: AiringTimelineSource) -> String {
        switch source {
        case .tvMaze: "TVmaze"
        case .tmdbExpected: "TMDb"
        case .history: "History"
        case .demo: "Demo"
        }
    }

    private static func metadata(for entry: AnimeEntry) -> String {
        var parts: [String] = []
        if let date = entry.onAirDate {
            parts.append(date.formatted(.dateTime.year()))
        }
        switch entry.type {
        case .movie: parts.append("Movie")
        case .series: parts.append("TV")
        case .season: parts.append("Season")
        }

        // The app is an anime library; omit TMDb's Animation genre from widget metadata.
        let genreIDs =
            (entry.detail?.genreIDs
            ?? entry.parentSeriesEntry?.detail?.genreIDs
            ?? []).filter { $0 != 16 }
        let genres = EntryDetailViewModel.localizedGenreNames(
            genreIDs,
            language: .resolvedAnimeInfoLanguage()
        ).prefix(2)
        parts.append(contentsOf: genres)
        return parts.joined(separator: " · ")
    }

    private static func watchStatusString(_ status: AnimeEntry.WatchStatus) -> String {
        switch status {
        case .planToWatch: "planToWatch"
        case .watching: "watching"
        case .watched: "watched"
        case .dropped: "dropped"
        }
    }

    private static func normalized(_ value: String?) -> String? {
        guard let value else { return nil }
        let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }
}
