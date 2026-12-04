//
//  AiringTimelineRefreshService.swift
//  AniShelf
//

import DataProvider
import Foundation
import WidgetKit
import os

@MainActor
final class AiringTimelineCache {
    static let shared = AiringTimelineCache()

    private(set) var items: [AiringTimelineItem] = []
    private(set) var refreshedAt: Date?

    func store(_ items: [AiringTimelineItem], refreshedAt: Date) {
        self.items = items
        self.refreshedAt = refreshedAt
    }

    func freshItems(maxAge: TimeInterval = 15 * 60) -> [AiringTimelineItem]? {
        guard let refreshedAt,
            Date().timeIntervalSince(refreshedAt) < maxAge,
            !items.isEmpty
        else { return nil }
        return items
    }
}

@MainActor
final class AiringTimelineRefreshService {
    static let shared = AiringTimelineRefreshService()

    private var isRefreshing = false
    private var lastAttempt: Date?
    private let logger = Logger(
        subsystem: .bundleIdentifier,
        category: "AiringTimelineRefresh"
    )

    /// Refreshes the airing timeline and widget snapshot without presenting the
    /// timeline. The panel adopts the same cache, so opening it does not refetch.
    func refreshIfNeeded(store: LibraryStore, force: Bool = false) async {
        if !force, let lastAttempt,
            Date().timeIntervalSince(lastAttempt) < 15 * 60
        {
            return
        }
        guard !isRefreshing else { return }
        isRefreshing = true
        lastAttempt = .now
        defer { isRefreshing = false }

        let model = AiringTimelineModel(store: store)
        await model.refreshAndWait(historyDays: 0)
        guard model.phase == .loaded, let refreshedAt = model.lastRefreshedAt else {
            logger.debug("Background timeline refresh did not produce a snapshot.")
            return
        }

        AiringTimelineCache.shared.store(model.items, refreshedAt: refreshedAt)
        AiringWidgetSnapshotPublisher.publish(
            items: model.items,
            entries: store.library,
            folders: store.categories.map {
                AiringWidgetFolder(id: $0.id, name: $0.name)
            }
        )
    }

    func refreshAfterWidgetRequest(store: LibraryStore) async {
        await refreshIfNeeded(store: store, force: true)
    }
}
