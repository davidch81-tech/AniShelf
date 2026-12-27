# 064 — Android notebook

| | |
| --- | --- |
| **Status** | Implemented ([action](001-action.md)) |
| **Anchor date** | 2026-12-27 |
| **Related** | [Episode notes](../033-episode-notes/000-plan.md), [Android recap](../065-android-recap/000-plan.md) |

## Background

The notebook should help users find their reflections by work, episode and topic. The original work header covered the artwork with a large identity card.

## Approach

Show counts, recent edits, search and excerpts in the library notebook. Place the shared immersive hero above the logo and count. Use episode stills where metadata is cached.

Offer labeled editor controls for local images, dialogue quotes, time markers and custom tags. Explain them on first entry to editing and provide a way to reopen help. Keep portable text in the note field and reuse the existing local image attachment flow. Persist an independent work-note edit timestamp to support sorting and Android backups.

## Acceptance

Check that the logo and count sit below the hero with and without a backdrop. Exercise each editor control, save and reopen the note, and search for a tag across works. Confirm that old notes, image attachments and viewing records survive migration and that unrelated work edits leave note ordering stable.
