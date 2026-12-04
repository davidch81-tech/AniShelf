//
//  AiringWidgets.swift
//  AiringWidgets
//

import ImageIO
import SwiftUI
import UIKit
import WidgetKit

@main
struct AniShelfWidgetBundle: WidgetBundle {
    var body: some Widget {
        AiringUpcomingWidget()
        AiringRandomWidget()
    }
}

// MARK: - Links

fileprivate func upcomingWidgetURL(for item: AiringWidgetUpcoming) -> URL {
    var components = URLComponents()
    components.scheme = "anishelf"
    components.host = "airing-episode"
    components.queryItems = [
        URLQueryItem(name: "entry", value: item.entryIdentityRawID),
        URLQueryItem(name: "season", value: item.seasonNumber.map(String.init)),
        URLQueryItem(name: "episode", value: item.episodeNumber.map(String.init)),
        URLQueryItem(name: "date", value: String(item.airDate.timeIntervalSince1970))
    ].compactMap { item in
        guard let value = item.value, !value.isEmpty else { return nil }
        return URLQueryItem(name: item.name, value: value)
    }
    return components.url ?? URL(string: "anishelf://airing")!
}

fileprivate func randomWidgetURL(for item: AiringWidgetRandom?) -> URL? {
    guard let item else { return URL(string: "anishelf://airing") }
    var components = URLComponents()
    components.scheme = "anishelf"
    components.host = "entry"
    components.queryItems = [URLQueryItem(name: "id", value: item.id)]
    return components.url
}

// MARK: - Timeline entry

struct AiringWidgetEntry: TimelineEntry {
    let date: Date
    let snapshot: AiringWidgetSnapshot
    let randomIndex: Int
    var selectedRandom: AiringWidgetRandom? = nil
    var imageData: [URL: Data] = [:]

    var randomItem: AiringWidgetRandom? {
        if let selectedRandom { return selectedRandom }
        guard !snapshot.random.isEmpty else { return nil }
        return snapshot.random[randomIndex % snapshot.random.count]
    }
}

// MARK: - Upcoming provider

struct AiringWidgetProvider: TimelineProvider {
    func placeholder(in context: Context) -> AiringWidgetEntry {
        AiringWidgetEntry(date: .now, snapshot: .placeholder, randomIndex: 0)
    }

    func getSnapshot(
        in context: Context,
        completion: @escaping @Sendable (AiringWidgetEntry) -> Void
    ) {
        let snapshot = AiringWidgetStorage.load() ?? .placeholder
        completion(
            AiringWidgetEntry(date: .now, snapshot: snapshot, randomIndex: 0)
        )
    }

    nonisolated func getTimeline(
        in context: Context,
        completion: @escaping @Sendable (Timeline<AiringWidgetEntry>) -> Void
    ) {
        let now = Date()
        let entry = makeEntry(date: now)
        let nextRefresh =
            Calendar.autoupdatingCurrent.date(
                byAdding: .minute,
                value: 30,
                to: now
            ) ?? now.addingTimeInterval(1_800)
        completion(Timeline(entries: [entry], policy: .after(nextRefresh)))
    }

    private func makeEntry(date: Date) -> AiringWidgetEntry {
        let snapshot = AiringWidgetStorage.load() ?? .placeholder
        let slot = Int(date.timeIntervalSince1970 / 1_800)
        let index = snapshot.random.isEmpty ? 0 : abs(slot) % snapshot.random.count
        let urls = snapshot.upcoming.first.map { [$0.stillURL, $0.posterURL].compactMap { $0 } } ?? []
        let images = AiringWidgetImageLoader.loadCachedImages(urls)
        return AiringWidgetEntry(
            date: date,
            snapshot: snapshot,
            randomIndex: index,
            imageData: images
        )
    }
}

// MARK: - Widgets

struct AiringUpcomingWidget: Widget {
    let kind = "AiringUpcomingWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: AiringWidgetProvider()) { entry in
            AiringUpcomingWidgetView(entry: entry)
                .containerBackground(for: .widget) {
                    AiringWidgetBackdrop()
                }
        }
        .configurationDisplayName("Recently Airing")
        .description("Show the next episodes from your Recently Airing timeline.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        .contentMarginsDisabled()
    }
}

struct AiringRandomWidget: Widget {
    let kind = "AiringRandomWidget"

    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: kind,
            intent: AiringRandomWidgetConfigurationIntent.self,
            provider: AiringRandomWidgetProvider()
        ) { entry in
            AiringRandomWidgetView(entry: entry)
                .containerBackground(for: .widget) {
                    AiringWidgetBackdrop()
                }
                .widgetURL(randomWidgetURL(for: entry.randomItem))
        }
        .configurationDisplayName("Random from Library")
        .description("Show a random title from your library.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
        .contentMarginsDisabled()
    }
}

// MARK: - Upcoming views

fileprivate struct AiringUpcomingWidgetView: View {
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.widgetRenderingMode) private var renderingMode
    @Environment(\.widgetFamily) private var family
    let entry: AiringWidgetEntry

    private var smallTextPanel: Color {
        guard renderingMode == .fullColor else { return .clear }
        return colorScheme == .dark ? .black : .white
    }

    var body: some View {
        Group {
            if let first = entry.snapshot.upcoming.first {
                if family == .systemSmall {
                    smallContent(first)
                } else if family == .systemLarge {
                    largeContent(first)
                } else {
                    mediumContent(first)
                }
            } else {
                AiringWidgetEmptyView(
                    title: "No upcoming episodes",
                    subtitle: "Open Recently Airing to sync this widget."
                )
                .padding(14)
            }
        }
    }

    private func smallContent(_ item: AiringWidgetUpcoming) -> some View {
        let stillURL = item.stillURL
        let imageURL =
            stillURL.flatMap { entry.imageData[$0] != nil ? $0 : nil }
            ?? item.posterURL
        let imageData = imageURL.flatMap { entry.imageData[$0] }

        return Link(destination: upcomingWidgetURL(for: item)) {
            GeometryReader { proxy in
                let imageHeight = proxy.size.height * 0.62
                VStack(spacing: 0) {
                    WidgetRemoteImage(url: imageURL, data: imageData)
                        .frame(width: proxy.size.width, height: imageHeight)
                        .clipped()

                    VStack(alignment: .leading, spacing: 4) {
                        Text(item.seriesTitle)
                            .font(.subheadline.weight(.bold))
                            .foregroundStyle(.primary)
                            .lineLimit(2)

                        HStack(spacing: 5) {
                            if !item.episodeCode.isEmpty {
                                Text(item.episodeCode)
                            }
                            Text(item.airDate, format: .dateTime.hour().minute())
                                .monospacedDigit()
                        }
                        .font(.caption2.weight(.medium))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)

                        Spacer(minLength: 0)
                    }
                    .padding(10)
                    .frame(
                        maxWidth: .infinity,
                        maxHeight: .infinity,
                        alignment: .topLeading
                    )
                    .background(smallTextPanel)
                }
                .frame(width: proxy.size.width, height: proxy.size.height)
                .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
            }
        }
        .buttonStyle(.plain)
    }

    // MARK: Medium

    private func mediumContent(_ item: AiringWidgetUpcoming) -> some View {
        if renderingMode == .fullColor,
            let stillURL = item.stillURL,
            let data = entry.imageData[stillURL]
        {
            return AnyView(fullBleedContent(item, imageData: data))
        }
        return AnyView(
            Link(destination: upcomingWidgetURL(for: item)) {
                AiringUpcomingRow(
                    item: item,
                    compact: true,
                    imageURL: item.posterURL,
                    imageData: item.posterURL.flatMap { entry.imageData[$0] },
                    usesPoster: true
                )
                .padding(14)
            }
            .buttonStyle(.plain)
        )
    }

    private func fullBleedContent(
        _ item: AiringWidgetUpcoming,
        imageData: Data
    ) -> some View {
        Link(destination: upcomingWidgetURL(for: item)) {
            GeometryReader { proxy in
                ZStack(alignment: .bottomLeading) {
                    WidgetRemoteImage(url: item.stillURL, data: imageData)
                        .frame(width: proxy.size.width, height: proxy.size.height)
                        .clipped()

                    LinearGradient(
                        colors: colorScheme == .dark
                            ? [
                                .black.opacity(0.38),
                                .black.opacity(0.64),
                                .black.opacity(0.94)
                            ]
                            : [
                                .black.opacity(0.18),
                                .black.opacity(0.48),
                                .black.opacity(0.88)
                            ],
                        startPoint: .top,
                        endPoint: .bottom
                    )

                    VStack(alignment: .leading, spacing: 5) {
                        HStack(alignment: .firstTextBaseline, spacing: 8) {
                            Text("Recently Airing Episode")
                                .font(.caption2.weight(.bold))
                                .foregroundStyle(.orange)
                            Spacer(minLength: 4)
                            Text(item.airDate, format: .dateTime.hour().minute())
                                .font(.caption.weight(.semibold).monospacedDigit())
                                .foregroundStyle(.white)
                        }

                        HStack(alignment: .firstTextBaseline, spacing: 8) {
                            Text(item.seriesTitle)
                                .font(.title3.weight(.bold))
                                .foregroundStyle(.white)
                                .lineLimit(1)
                                .layoutPriority(1)

                            Text(item.episodeTitle)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(.white.opacity(0.88))
                                .lineLimit(1)
                                .truncationMode(.tail)
                        }

                        HStack(spacing: 5) {
                            if !item.episodeCode.isEmpty {
                                Text(item.episodeCode)
                                    .font(.caption2.monospacedDigit())
                            }
                            Text(item.sourceText)
                                .font(.caption2)
                            if item.isExpected {
                                Text("Expected")
                                    .font(.caption2)
                            }
                        }
                        .foregroundStyle(.white.opacity(0.74))

                        if let synopsis = item.synopsis, !synopsis.isEmpty {
                            Text(synopsis)
                                .font(.caption)
                                .foregroundStyle(.white.opacity(0.9))
                                .lineLimit(2)
                        }
                    }
                    .padding(.horizontal, 16)
                    .padding(.bottom, 14)
                    .padding(.top, 12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .shadow(color: .black.opacity(0.9), radius: 4, y: 1)
                }
            }
        }
        .buttonStyle(.plain)
    }

    private func largeContent(_ item: AiringWidgetUpcoming) -> some View {
        GeometryReader { proxy in
            let imageURL =
                item.stillURL.flatMap { entry.imageData[$0] != nil ? $0 : nil }
                ?? item.posterURL
            let imageData = imageURL.flatMap { entry.imageData[$0] }
            Link(destination: upcomingWidgetURL(for: item)) {
                VStack(spacing: 0) {
                    WidgetRemoteImage(url: imageURL, data: imageData)
                        .frame(width: proxy.size.width, height: proxy.size.width * 9.0 / 16.0)
                        .clipped()

                    VStack(alignment: .leading, spacing: 5) {
                        Text("Recently Airing Episode")
                            .font(.caption.weight(.bold))
                            .foregroundStyle(.orange)
                            .lineLimit(1)

                        HStack(alignment: .firstTextBaseline, spacing: 8) {
                            Text(item.seriesTitle)
                                .font(.title3.weight(.bold))
                                .foregroundStyle(.primary)
                                .lineLimit(1)
                                .layoutPriority(1)

                            Text(item.episodeTitle)
                                .font(.subheadline.weight(.medium))
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                                .truncationMode(.tail)
                        }
                        HStack(spacing: 5) {
                            if !item.episodeCode.isEmpty {
                                Text(item.episodeCode)
                                    .font(.caption.monospacedDigit())
                            }
                            Text(item.sourceText)
                                .font(.caption)
                            if item.isExpected {
                                Text("Expected")
                                    .font(.caption)
                            }
                            Spacer(minLength: 4)
                            Text(item.airDate, format: .dateTime.hour().minute())
                                .font(.caption.weight(.semibold).monospacedDigit())
                        }
                        .foregroundStyle(.secondary)

                        if let synopsis = item.synopsis, !synopsis.isEmpty {
                            Text(synopsis)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .lineLimit(4)
                        }
                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                    .background(smallTextPanel)
                }
                .frame(width: proxy.size.width, height: proxy.size.height, alignment: .top)
                .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
            }
            .buttonStyle(.plain)
        }
    }
}

fileprivate struct AiringUpcomingRow: View {
    let item: AiringWidgetUpcoming
    let compact: Bool
    let imageURL: URL?
    let imageData: Data?
    let usesPoster: Bool

    var body: some View {
        HStack(alignment: .top, spacing: compact ? 12 : 14) {
            if usesPoster {
                WidgetRemoteImage(url: imageURL, data: imageData)
                    .frame(
                        width: compact ? 72 : 96,
                        height: compact ? 108 : 144
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            } else {
                WidgetRemoteImage(url: imageURL, data: imageData)
                    .frame(
                        width: compact ? 108 : 160,
                        height: compact ? 72 : 90
                    )
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            }

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text("Recently Airing Episode")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(.orange)
                    Spacer(minLength: 4)
                    Text(item.airDate, format: .dateTime.hour().minute())
                        .font(.caption2.weight(.semibold).monospacedDigit())
                        .foregroundStyle(.orange)
                }

                HStack(alignment: .firstTextBaseline, spacing: 6) {
                    Text(item.seriesTitle)
                        .font(compact ? .subheadline.weight(.semibold) : .headline.weight(.semibold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                        .layoutPriority(1)

                    Text(item.episodeTitle)
                        .font(.caption2.weight(.medium))
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                        .truncationMode(.tail)
                }

                HStack(spacing: 5) {
                    if !item.episodeCode.isEmpty {
                        Text(item.episodeCode)
                            .font(.caption2.monospacedDigit())
                    }
                    Text(item.sourceText)
                        .font(.caption2)
                    if item.isExpected {
                        Text("Expected")
                            .font(.caption2)
                    }
                }
                .foregroundStyle(.secondary)

                if let synopsis = item.synopsis, !synopsis.isEmpty {
                    Text(synopsis)
                        .font(compact ? .caption2 : .caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(compact ? 2 : 3)
                }

                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

// MARK: - Random views

fileprivate struct AiringRandomWidgetView: View {
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.widgetRenderingMode) private var renderingMode
    let entry: AiringWidgetEntry

    private var textPanel: Color {
        guard renderingMode == .fullColor else { return .clear }
        return colorScheme == .dark ? .black : .white
    }

    var body: some View {
        Group {
            if let item = entry.randomItem {
                if family == .systemLarge {
                    largeContent(item)
                } else if family == .systemSmall {
                    smallContent(item)
                } else {
                    mediumContent(item)
                }
            } else {
                AiringWidgetEmptyView(
                    title: "Library is empty",
                    subtitle: "Add a title to AniShelf to show it here."
                )
                .padding(14)
            }
        }
    }

    private func smallContent(_ item: AiringWidgetRandom) -> some View {
        GeometryReader { proxy in
            VStack(spacing: 0) {
                WidgetRemoteImage(
                    url: item.posterURL,
                    data: item.posterURL.flatMap { entry.imageData[$0] }
                )
                .frame(width: proxy.size.width, height: proxy.size.height * 0.62)
                .clipped()

                VStack(alignment: .leading, spacing: 3) {
                    Text(item.title)
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(2)
                    if !item.metadata.isEmpty {
                        Text(item.metadata)
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 0)
                }
                .padding(9)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .background(textPanel)
            }
            .frame(width: proxy.size.width, height: proxy.size.height)
            .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
        }
    }

    private func mediumContent(_ item: AiringWidgetRandom) -> some View {
        HStack(alignment: .top, spacing: 12) {
            WidgetRemoteImage(
                url: item.posterURL,
                data: item.posterURL.flatMap { entry.imageData[$0] }
            )
            .frame(width: 86, height: 129)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))

            VStack(alignment: .leading, spacing: 5) {
                Text(item.title)
                    .font(.headline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .lineLimit(2)
                if !item.metadata.isEmpty {
                    Text(item.metadata)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                if !item.overview.isEmpty {
                    Text(item.overview)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(4)
                }
                Spacer(minLength: 0)
            }
            .padding(12)
            .background(.clear)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(14)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(textPanel)
        .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
    }

    private func largeContent(_ item: AiringWidgetRandom) -> some View {
        GeometryReader { proxy in
            let cardWidth = proxy.size.width
            let landscapeURL = landscapeImageURL(for: item)
            VStack(spacing: 0) {
                WidgetRemoteImage(
                    url: landscapeURL,
                    data: landscapeURL.flatMap { entry.imageData[$0] }
                )
                .frame(width: cardWidth, height: cardWidth * 9.0 / 16.0)
                .clipped()

                VStack(alignment: .leading, spacing: 5) {
                    Text(item.title)
                        .font(.title3.weight(.bold))
                        .foregroundStyle(.primary)
                        .lineLimit(1)
                    if !item.metadata.isEmpty {
                        Text(item.metadata)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    if !item.overview.isEmpty {
                        Text(item.overview)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                            .lineLimit(4)
                    }
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .background(textPanel)
            }
            .frame(width: cardWidth, height: proxy.size.height, alignment: .top)
            .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
        }
    }

    private func landscapeImageURL(for item: AiringWidgetRandom) -> URL? {
        if let backdropURL = item.backdropURL, entry.imageData[backdropURL] != nil {
            return backdropURL
        }
        if let posterURL = item.posterURL, entry.imageData[posterURL] != nil {
            return posterURL
        }
        return item.backdropURL ?? item.posterURL
    }
}

// MARK: - Shared chrome

enum AiringWidgetImageLoader {
    static func loadCached(_ url: URL) -> Data? {
        AiringWidgetImageCache.load(url)
    }

    static func loadCachedImages(_ urls: [URL]) -> [URL: Data] {
        Dictionary(
            uniqueKeysWithValues: Set(urls).compactMap { url in
                loadCached(url).map { (url, $0) }
            })
    }

    static func loadImages(_ urls: [URL]) async -> [URL: Data] {
        var images = loadCachedImages(urls)
        let missingURLs = Set(urls).filter { images[$0] == nil }
        await withTaskGroup(of: (URL, Data?).self) { group in
            for url in missingURLs {
                group.addTask { (url, await load(url)) }
            }
            for await (url, data) in group {
                if let data {
                    images[url] = data
                }
            }
        }
        return images
    }

    static func load(_ url: URL) async -> Data? {
        if let cached = loadCached(url) { return cached }
        guard let data = await AiringWidgetImageCache.download(url) else { return nil }
        AiringWidgetImageCache.save(data, for: url)
        return data
    }
}

fileprivate struct WidgetRemoteImage: View {
    @Environment(\.colorScheme) private var colorScheme
    @State private var loadedData: Data?
    let url: URL?
    var data: Data?

    private var imageData: Data? { data ?? loadedData }

    private var placeholderFill: Color {
        colorScheme == .dark ? .white.opacity(0.08) : .black.opacity(0.06)
    }

    private var placeholderGlyph: Color {
        colorScheme == .dark ? .white.opacity(0.35) : .black.opacity(0.28)
    }

    private func downsampledImage(from data: Data) -> UIImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil) else {
            return nil
        }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: 1_200
        ]
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
        else {
            return nil
        }
        return UIImage(cgImage: image)
    }

    var body: some View {
        Color.clear
            .overlay {
                if let imageData, let image = downsampledImage(from: imageData) {
                    Image(uiImage: image)
                        .resizable()
                        .widgetAccentedRenderingMode(.fullColor)
                        .scaledToFill()
                } else {
                    placeholder
                }
            }
            .clipped()
            .accessibilityHidden(true)
            .task(id: url) {
                guard data == nil, let url else { return }
                loadedData = nil
                loadedData = await AiringWidgetImageLoader.load(url)
            }
    }

    private var placeholder: some View {
        ZStack {
            placeholderFill
            Image(systemName: "photo")
                .font(.title3.weight(.light))
                .foregroundStyle(placeholderGlyph)
        }
    }
}

fileprivate struct AiringWidgetBackdrop: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        LinearGradient(
            colors: colorScheme == .dark
                ? [
                    Color(red: 0.05, green: 0.05, blue: 0.06),
                    Color(red: 0.10, green: 0.10, blue: 0.12)
                ]
                : [.white, Color(red: 0.95, green: 0.95, blue: 0.96)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
    }
}

fileprivate struct AiringWidgetEmptyView: View {
    @Environment(\.colorScheme) private var colorScheme
    let title: String
    let subtitle: String

    private var primaryText: Color {
        colorScheme == .dark ? .white : .black.opacity(0.86)
    }

    private var secondaryText: Color {
        colorScheme == .dark ? .white.opacity(0.62) : .black.opacity(0.56)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.headline.weight(.semibold))
                .foregroundStyle(primaryText)
            Text(subtitle)
                .font(.caption)
                .foregroundStyle(secondaryText)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }
}
