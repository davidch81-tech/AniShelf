# 068 — Android launcher shortcuts

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-28 |
| **Baseline** | Android 0.2.22 (`2014cb4b`) |
| **Target** | Android 0.2.23, version code 67 |

## Behavior

Touch and hold the AniShelf app icon on a compatible Android launcher to see four actions. Each opens the same screen as its in-app counterpart.

| Shortcut ID | Label | Destination |
| --- | --- | --- |
| `categories` | 分类 / Categories | Category list |
| `schedule` | 时间表 / Schedule | Existing airing schedule |
| `notebook` | 笔记本 / Notebook | Library-wide notebook |
| `search` | 搜索 / Search | Existing search hub |

A cold launch adds the destination above the library, so Back reaches the library. A warm launch opens the destination above the current page and keeps the existing task. Reopening the current destination adds no duplicate. A pending shortcut waits for first-run setup to finish and is consumed once. A normal icon launch uses the app's usual task behavior.

## Design

Declare four stable IDs and localized icon labels as static shortcuts, available as soon as the package is installed or upgraded. Static shortcut intents clear their target task. An invisible activity with empty task affinity receives them and forwards only the four recognized actions to the existing MainActivity using `NEW_TASK | CLEAR_TOP | SINGLE_TOP`. MainActivity keeps the pending destination until Compose has installed its navigation graph and completed first-run setup. Preserve the pending action across recreation without replaying a consumed one. Android defines display order and the launcher can limit how many actions it shows. [Android shortcut creation](https://developer.android.com/develop/ui/compose/system/shortcuts/creating-shortcuts) · [Android shortcut task behavior](https://developer.android.com/develop/ui/compose/system/shortcuts/managing-shortcuts)

## Acceptance

- Verify all four packaged IDs, labels, icons, and action-to-route mappings, including rejection of unrelated actions.
- Upgrade the prior debug APK in place on a physical Android device. Verify launcher visibility, destination and Back for each action, repeat entry, normal launch, and retention of existing library data.
- Re-run the Android JVM, notebook SQLite and lint checks. Revisit the preceding release's detail, episodes, notebook, share and back-to-top behavior where the device and existing data allow.

## Amendments

- 2026-12-28 · [Scale up launcher symbols in 0.2.24](002-icon-scale.md).
- 2026-12-28 · [Open the shortcut destination directly in 0.2.25](003-direct-open.md).
