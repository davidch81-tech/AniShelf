> [!NOTE]
> **Unofficial fork.** This repository is a personal fork of
> [AniShelf](https://github.com/samuelhe52/AniShelf) by [@samuelhe52](https://github.com/samuelhe52),
> kept for personal study and for testing changes that may be submitted upstream as pull requests.
> It is **not** an official build and carries no endorsement.
>
> Use the official release: [GitHub](https://github.com/samuelhe52/AniShelf) ·
> [App Store](https://apps.apple.com/app/id6759359144) ·
> [TestFlight](https://testflight.apple.com/join/ns3sS38X).
>
> Report official-build issues to the upstream tracker, not here.
> Official community group: QQ **1091018757** (mainly Chinese).

<div align="center">
  <img src="docs/images/anishelf-icon.webp" alt="AniShelf app icon" width="160" />

  <h1>AniShelf</h1>

  <p>A native app for tracking and managing your anime library on iPhone, iPad, and Mac.</p>

  <p>
    <img src="https://img.shields.io/badge/platform-iOS%20%C2%B7%20iPadOS%20%C2%B7%20macOS%2026%2B-34C759" alt="iOS, iPadOS, and macOS 26 or later" />
    <img src="https://img.shields.io/badge/license-Apache%202.0-blue" alt="Apache License 2.0" />
    <a href="https://apps.apple.com/app/id6759359144"><img src="https://img.shields.io/badge/App%20Store-Download%20now-007AFF?logo=apple&logoColor=white" alt="Download AniShelf on the App Store" /></a>
  </p>

  <p><a href="README.zh-CN.md">中文</a> · <a href="https://anishelf.konakona.dev">Website</a> · <a href="docs/anishelf_overview.en.md">User Guide</a> · <a href="#android-preview">Android preview</a> · <a href="docs/screenshots.md">Apple screenshots</a> · <a href="https://testflight.apple.com/join/ns3sR38X">TestFlight Beta</a></p>

  <p>QQ group: 1091018757 (discussion is mainly in Chinese)</p>
</div>

## Android preview

This fork includes an unofficial Android port built with Kotlin and Jetpack Compose. [Browse the source](android/app/src/main/java/dev/davidhua/anishelf) · [Build and test](android/README.md#构建与测试)

### Three ways to browse your library

Tap the view switcher in the lower left to choose **Grid**, **List**, or **CoverFlow**, shown from left to right. Scan posters in the grid, or switch to the list to compare summaries, progress, and ratings. In portrait CoverFlow, swipe through the posters and tap the center one to open its details.

<p align="center">
  <a href=".marketing/screenshots/Android/Phone/01_Poster_Grid.png"><img width="32%" src=".marketing/screenshots/Android/Phone/01_Poster_Grid.png" alt="Poster grid with titles and watch status or episode progress below each cover" /></a>
  <a href=".marketing/screenshots/Android/Phone/04_Detailed_List.png"><img width="32%" src=".marketing/screenshots/Android/Phone/04_Detailed_List.png" alt="Library list showing summaries, favorites, and personal ratings alongside posters" /></a>
  <a href=".marketing/screenshots/Android/Phone/02_CoverFlow.png"><img width="32%" src=".marketing/screenshots/Android/Phone/02_CoverFlow.png" alt="Portrait CoverFlow with Family Guy centered above its release year and episode progress" /></a>
</p>

### CoverFlow in landscape

Rotate your phone for a full-screen CoverFlow view. The selected poster fills the center, with neighboring covers fanned out on either side. Tap a side poster to bring it to the center.

<p align="center">
  <a href=".marketing/screenshots/Android/Phone/07_Landscape_CoverFlow.jpg"><img width="100%" src=".marketing/screenshots/Android/Phone/07_Landscape_CoverFlow.jpg" alt="Landscape CoverFlow with Musashi no Ken in the center and angled posters reflected below" /></a>
</p>

### From airtimes to watch history

- **Schedule (left).** Select a date to see episode numbers and local airtimes. December 27 has four episodes on the schedule.
- **Series details (center).** Check the airing status, TMDb rating, and episode runtime. Open the episode list just below the synopsis.
- **My record (right).** Set your watch status, add start and finish dates, and adjust episode progress with the slider or plus and minus buttons. You can also rate the series and write notes.

<p align="center">
  <a href=".marketing/screenshots/Android/Phone/03_Airing_Schedule.png"><img width="32%" src=".marketing/screenshots/Android/Phone/03_Airing_Schedule.png" alt="December 27 selected in the weekly schedule, with four episodes and their airtimes" /></a>
  <a href=".marketing/screenshots/Android/Phone/05_Anime_Details.png"><img width="32%" src=".marketing/screenshots/Android/Phone/05_Anime_Details.png" alt="Series artwork above a TMDb rating of 7.2, 12 episodes, a 24-minute runtime, and a link to the episode list" /></a>
  <a href=".marketing/screenshots/Android/Phone/06_Watch_Log.png"><img width="32%" src=".marketing/screenshots/Android/Phone/06_Watch_Log.png" alt="Completed status selected, with viewing dates, an episode slider, and a notes button" /></a>
</p>

### Android contributors

| Contributor | Role in this fork |
| --- | --- |
| [@davidch81-tech](https://github.com/davidch81-tech) | Maintains the fork, directs the Android port and tests it on device. |
| [DeepSeek Harness](https://github.com/deepseek-ai/deepseek-harness) | AI assistance with the initial Android implementation. |
| [OpenAI Codex](https://openai.com/codex/) | AI assistance with Material 3 Expressive settings, series and episode details, build setup and tests. |

The original [AniShelf](https://github.com/samuelhe52/AniShelf) is by [@samuelhe52](https://github.com/samuelhe52).

---

## Features

### 📚 Browse and track

- **Four views:** switch between a poster grid, a CoverFlow gallery, a detailed list, and a timeline of airing shows.
- **Categories:** organize anime into custom categories, describe them in natural language, and find matches automatically.
- **Track Progress:** track watch status, scores, episode-level progress, and rewatches, and bookmark episodes.
- **Episode Notes:** write a note for each episode, alongside an overall note for the series or season.
- **Broadcast & Reminders:** view broadcast airtimes for eligible anime and set reminders for each new episode, before or after airtime. The Timeline (Recently Airing on Mac) shows recent and upcoming episodes across your library.
- **Open In:** jump from an entry to Infuse, Kazumi, or bilibili.

<p align="center">
  <img width="32%" src=".marketing/screenshots/ios/01-poster-grid-view.jpeg" alt="Poster grid view" />
  <img width="32%" src=".marketing/screenshots/ios/02-coverflow-gallery.jpeg" alt="CoverFlow gallery" />
  <img width="32%" src=".marketing/screenshots/ios/07-timeline.jpeg" alt="Timeline of airing episodes" />
  <br />
  <img width="32%" src=".marketing/screenshots/ios/03-library-list-view.jpeg" alt="Library list view" />
  <img width="32%" src=".marketing/screenshots/ios/04-anime-detail-overview.jpeg" alt="Anime detail overview" />
  <img width="32%" src=".marketing/screenshots/ios/05-watch-management-sheet.jpeg" alt="Watch management sheet" />
</p>

### 🖥️ iPad and Mac

A sidebar holds your categories, and the entry you pick opens in an inspector beside the library. Open more windows, each with its own category, filters, sorting, and view mode.

<p align="center">
  <img width="640" src=".marketing/screenshots/ipad/01-grid-view-inspector.jpeg" alt="iPad: poster grid with the entry inspector" />
</p>

### 🌌 Mac screen saver

Show your library's posters and artwork as a macOS screen saver. Choose which entries appear, pick a layout and the details on each slide, and install it from Settings. It updates as your library changes.

<p align="center">
  <img width="640" src=".marketing/screenshots/mac/screen-saver/01-editorial-cover.jpeg" alt="Editorial Cover screen saver layout" />
</p>

### ☁️ Sync, backup, and the terminal

- **iCloud Sync** keeps your library and preferences the same on every device.
- **Backup and export.** Back up and restore your library and settings, or export it as CSV, JSON, a spreadsheet, and more.
- **Metadata in English, Chinese, or Japanese**, searched and fetched from TMDb.
- **[anishelf-cli](https://github.com/samuelhe52/anishelf-cli)** gives you, or your coding agent, read-only access to your library with the `ani` command. Agents can follow its [SKILL.md](https://github.com/samuelhe52/anishelf-cli/blob/main/skills/anishelf-cli/SKILL.md).

**More screenshots, including dark mode, iPhone Duo, Mac, and every screen saver layout: [Screenshots](docs/screenshots.md).**

## Get AniShelf

Download it from the [App Store](https://apps.apple.com/app/id6759359144) for iPhone, iPad, and Mac (iOS, iPadOS, and macOS 26 or later), or join the [TestFlight Beta](https://testflight.apple.com/join/ns3sR38X) to try new features first.

> AniShelf needs a free TMDb API key, which you can get from [The Movie Database](https://www.themoviedb.org/settings/api).

## Development

Requires Xcode 27 and Swift 6.

```bash
git clone https://github.com/samuelhe52/AniShelf.git
cd AniShelf
make hooks                   # enables the pre-commit checks
open MyAnimeList.xcodeproj   # then ⌘R; the app asks for your TMDb API key on first launch
```

`make help` lists the build, run, and test targets. The Xcode project and internal directories still use the app's former name, **MyAnimeList**.

Pull requests are welcome. Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/) with an imperative, capitalized subject, for example `feat: Add library search`.

## License

Apache License 2.0. See [LICENSE](LICENSE).

## Acknowledgments

- [The Movie Database (TMDb)](https://www.themoviedb.org/) for its comprehensive anime database
- [Kingfisher](https://github.com/onevcat/Kingfisher) for image loading and caching
