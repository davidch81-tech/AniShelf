# 063.005 — Episode progress compatibility

## Context

Android 0.1.29 stores watched-through prefixes. Individual edits can introduce gaps and marks beyond a gap. An override removed by undo cannot supersede a previously exported copy of that override.

## Decision

Preserve the Room 17→18 migration's existing prefixes. Project resolved progress to its longest contiguous prefix for older readers. Store the original baseline and timestamped overrides in Android backups so current readers can reconstruct gaps and isolated marks. Undo writes the previous effective value with a fresh timestamp so it survives merging on another device. A versioned backup that omits a season's baseline preserves that season's local default on merge.

## Evidence

The SQLite migration check preserved existing entry values, matched Room's generated table metadata and verified that deleting an entry cascades to its watch rows. The Android unit tests exercise the JSON projection, old backup recovery, sparse merges and undo replay. Both backup containers use the same Android progress payload. The Apple store uses the same contiguous projection.

## Apple round trips and replay

A native Apple backup carries the contiguous projection. On Android merge, it can extend a local baseline, while shorter projections leave the local baseline intact. Existing episode overrides continue to take precedence. A snapshot with a superseded episode edit keeps the receiving entry’s watch status, tracking dates and rewatch state.
