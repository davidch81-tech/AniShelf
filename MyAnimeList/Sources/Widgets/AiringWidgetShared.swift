//
//  AiringWidgetShared.swift
//  AniShelf
//

import CryptoKit
import Foundation

/// A snapshot produced by the app and read by the widget extension.
struct AiringWidgetSnapshot: Codable, Sendable {
    var version: Int
    var generatedAt: Date
    var upcoming: [AiringWidgetUpcoming]
    var random: [AiringWidgetRandom]
    var folders: [AiringWidgetFolder]

    static let versionNumber = 1

    static let placeholder = AiringWidgetSnapshot(
        version: versionNumber,
        generatedAt: .now,
        upcoming: [
            AiringWidgetUpcoming(
                id: "placeholder-1",
                seriesTitle: "AniShelf",
                episodeTitle: "Episode",
                episodeCode: "S01E01",
                airDate: .now,
                stillURL: nil,
                posterURL: nil,
                synopsis: "Open AniShelf and refresh Recently Airing to sync the widget.",
                sourceText: "AniShelf",
                isExpected: false,
                entryIdentityRawID: "",
                seasonNumber: nil,
                episodeNumber: nil
            ),
            AiringWidgetUpcoming(
                id: "placeholder-2",
                seriesTitle: "Recently Airing",
                episodeTitle: "Episode",
                episodeCode: "S01E02",
                airDate: .now.addingTimeInterval(3_600),
                stillURL: nil,
                posterURL: nil,
                synopsis: nil,
                sourceText: "AniShelf",
                isExpected: false,
                entryIdentityRawID: "",
                seasonNumber: nil,
                episodeNumber: nil
            )
        ],
        random: [
            AiringWidgetRandom(
                id: "placeholder-random",
                title: "AniShelf",
                metadata: "Widget",
                overview: "Open AniShelf to sync your library with the widget.",
                posterURL: nil,
                backdropURL: nil,
                categoryIDs: [],
                watchStatus: "planToWatch",
                isFavorite: false
            )
        ],
        folders: []
    )
}

struct AiringWidgetUpcoming: Codable, Identifiable, Sendable {
    let id: String
    let seriesTitle: String
    let episodeTitle: String
    let episodeCode: String
    let airDate: Date
    let stillURL: URL?
    let posterURL: URL?
    let synopsis: String?
    let sourceText: String
    let isExpected: Bool
    let entryIdentityRawID: String
    let seasonNumber: Int?
    let episodeNumber: Int?
}

struct AiringWidgetRandom: Codable, Identifiable, Sendable {
    let id: String
    let title: String
    let metadata: String
    let overview: String
    let posterURL: URL?
    let backdropURL: URL?
    let categoryIDs: [String]
    let watchStatus: String
    let isFavorite: Bool
}

struct AiringWidgetFolder: Codable, Identifiable, Hashable, Sendable {
    let id: String
    let name: String
}

enum AiringWidgetStorage {
    static let appGroupIdentifier = "group.com.samuelhe.MyAnimeList"
    static let fileName = "AiringWidgetSnapshot.json"

    static var containerURL: URL? {
        FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: appGroupIdentifier
        )
    }

    static var fileURL: URL? {
        containerURL?.appendingPathComponent(fileName, isDirectory: false)
    }

    static func load() -> AiringWidgetSnapshot? {
        guard let fileURL, let data = try? Data(contentsOf: fileURL) else { return nil }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try? decoder.decode(AiringWidgetSnapshot.self, from: data)
    }

    static func save(_ snapshot: AiringWidgetSnapshot) throws {
        guard let fileURL else {
            throw CocoaError(.fileNoSuchFile)
        }
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        encoder.outputFormatting = [.sortedKeys]
        let data = try encoder.encode(snapshot)
        try data.write(to: fileURL, options: .atomic)
    }
}

enum AiringWidgetImageCache {
    private static let directoryName = "WidgetImageCache"
    private static let maximumCachedImages = 48

    static func load(_ url: URL) -> Data? {
        guard let fileURL = cacheFileURL(for: url) else { return nil }
        return try? Data(contentsOf: fileURL)
    }

    static func save(_ data: Data, for url: URL) {
        guard let fileURL = cacheFileURL(for: url) else { return }
        do {
            try FileManager.default.createDirectory(
                at: fileURL.deletingLastPathComponent(),
                withIntermediateDirectories: true
            )
            try data.write(to: fileURL, options: .atomic)
            pruneCache(keeping: fileURL)
        } catch {
            // The caller can still use the downloaded bytes for its current widget entry.
        }
    }

    static func download(_ url: URL) async -> Data? {
        var request = URLRequest(url: url)
        request.timeoutInterval = 3
        request.cachePolicy = .returnCacheDataElseLoad
        guard let (data, response) = try? await URLSession.shared.data(for: request),
            let http = response as? HTTPURLResponse,
            (200..<300).contains(http.statusCode)
        else { return nil }
        return data
    }

    private static func cacheFileURL(for url: URL) -> URL? {
        guard let containerURL = AiringWidgetStorage.containerURL else { return nil }
        let directory = containerURL.appendingPathComponent(directoryName, isDirectory: true)
        return directory.appendingPathComponent(cacheKey(for: url), isDirectory: false)
    }

    private static func cacheKey(for url: URL) -> String {
        SHA256.hash(data: Data(url.absoluteString.utf8))
            .map { String(format: "%02x", $0) }
            .joined()
    }

    private static func pruneCache(keeping currentFile: URL) {
        let directory = currentFile.deletingLastPathComponent()
        guard
            let files = try? FileManager.default.contentsOfDirectory(
                at: directory,
                includingPropertiesForKeys: [.contentModificationDateKey],
                options: [.skipsHiddenFiles]
            ), files.count > maximumCachedImages
        else { return }
        let oldestFirst = files.sorted {
            let left =
                (try? $0.resourceValues(forKeys: [.contentModificationDateKey]))?
                .contentModificationDate ?? .distantPast
            let right =
                (try? $1.resourceValues(forKeys: [.contentModificationDateKey]))?
                .contentModificationDate ?? .distantPast
            return left < right
        }
        for file in oldestFirst.prefix(files.count - maximumCachedImages)
        where file != currentFile {
            try? FileManager.default.removeItem(at: file)
        }
    }
}
