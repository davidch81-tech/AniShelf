//
//  AiringRandomWidgetConfiguration.swift
//  AiringWidgets
//

import AppIntents
import SwiftUI
import WidgetKit

enum AiringWidgetWatchFilter: String, AppEnum, CaseIterable, Sendable {
    case all
    case planToWatch
    case watching
    case watched
    case dropped
    case favorites

    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Filter"
    static let caseDisplayRepresentations: [Self: DisplayRepresentation] = [
        .all: "All",
        .planToWatch: "Plan to Watch",
        .watching: "Watching",
        .watched: "Watched",
        .dropped: "Dropped",
        .favorites: "Favorites"
    ]

    func matches(_ item: AiringWidgetRandom) -> Bool {
        switch self {
        case .all: true
        case .favorites: item.isFavorite
        case .planToWatch: item.watchStatus == "planToWatch"
        case .watching: item.watchStatus == "watching"
        case .watched: item.watchStatus == "watched"
        case .dropped: item.watchStatus == "dropped"
        }
    }
}

struct AiringWidgetFolderEntity: AppEntity, Hashable, Sendable {
    static let typeDisplayRepresentation: TypeDisplayRepresentation = "Folder"
    static let defaultQuery = AiringWidgetFolderQuery()

    let id: String
    let name: String

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: LocalizedStringResource(stringLiteral: name))
    }
}

struct AiringWidgetFolderQuery: EntityQuery {
    func entities(for identifiers: [String]) async throws -> [AiringWidgetFolderEntity] {
        let folders = AiringWidgetStorage.load()?.folders ?? []
        let byID = Dictionary(uniqueKeysWithValues: folders.map { ($0.id, $0) })
        return identifiers.compactMap { id in
            byID[id].map { AiringWidgetFolderEntity(id: $0.id, name: $0.name) }
        }
    }

    func suggestedEntities() async throws -> [AiringWidgetFolderEntity] {
        (AiringWidgetStorage.load()?.folders ?? []).map {
            AiringWidgetFolderEntity(id: $0.id, name: $0.name)
        }
    }

    func defaultResult() async -> AiringWidgetFolderEntity? {
        nil
    }
}

struct AiringRandomWidgetConfigurationIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "Random Widget"
    static let description = IntentDescription(
        "Choose a folder and filter for random library titles."
    )

    @Parameter(title: "Folder", description: "Limit titles to a library folder.")
    var folder: AiringWidgetFolderEntity?

    @Parameter(title: "Filter", default: .all)
    var filter: AiringWidgetWatchFilter

    static var parameterSummary: some ParameterSummary {
        Summary("Show \(\.$filter) from \(\.$folder)")
    }
}

struct AiringRandomWidgetProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> AiringWidgetEntry {
        AiringWidgetEntry(
            date: .now,
            snapshot: .placeholder,
            randomIndex: 0
        )
    }

    func snapshot(
        for configuration: AiringRandomWidgetConfigurationIntent,
        in context: Context
    ) async -> AiringWidgetEntry {
        await makeEntry(for: configuration, date: .now, context: context)
    }

    func timeline(
        for configuration: AiringRandomWidgetConfigurationIntent,
        in context: Context
    ) async -> Timeline<AiringWidgetEntry> {
        let now = Date()
        let entry = await makeEntry(for: configuration, date: now, context: context)
        let nextRefresh =
            Calendar.autoupdatingCurrent.date(
                byAdding: .minute,
                value: 30,
                to: now
            ) ?? now.addingTimeInterval(1_800)
        return Timeline(entries: [entry], policy: .after(nextRefresh))
    }

    private func makeEntry(
        for configuration: AiringRandomWidgetConfigurationIntent,
        date: Date,
        context: Context
    ) async -> AiringWidgetEntry {
        let stored = AiringWidgetStorage.load() ?? .placeholder
        let filtered = stored.random.filter { item in
            guard configuration.filter.matches(item) else { return false }
            guard let folder = configuration.folder else { return true }
            return item.categoryIDs.contains(folder.id)
        }

        let slot = Int(date.timeIntervalSince1970 / 1_800)
        let index = filtered.isEmpty ? 0 : abs(slot) % filtered.count
        let selected = filtered.isEmpty ? nil : filtered[index]
        let imageURLs: [URL]
        if context.family == .systemLarge {
            imageURLs = [selected?.backdropURL, selected?.posterURL].compactMap { $0 }
        } else {
            imageURLs = [selected?.posterURL].compactMap { $0 }
        }
        // Resolve selected images before returning the entry. A view task may
        // not finish before WidgetKit archives the rendered card.
        let images = await AiringWidgetImageLoader.loadImages(imageURLs)
        let entrySnapshot = AiringWidgetSnapshot(
            version: stored.version,
            generatedAt: stored.generatedAt,
            upcoming: stored.upcoming,
            random: selected.map { [$0] } ?? [],
            folders: stored.folders
        )
        return AiringWidgetEntry(
            date: date,
            snapshot: entrySnapshot,
            randomIndex: 0,
            selectedRandom: selected,
            imageData: images
        )
    }
}
