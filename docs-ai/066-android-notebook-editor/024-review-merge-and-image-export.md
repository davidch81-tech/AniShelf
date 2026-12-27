# 066.024 — Review merges and notebook image export

Room 18 reviews and Apple backups can lack a review edit time. The entry update time also changes during metadata refresh. Using it to decide which review wins would allow unrelated edits to erase a review.

`mergeReview` treats a missing field as no change and accepts incoming text into an empty, undated slot. A dated empty string records deletion. When texts differ and either review time is unknown or both times are equal, the importer keeps the local review and reports the conflict count. This can leave a newer Apple edit in the backup. Only comparable dates establish that an incoming edit or deletion is newer. Android exports continue to write the review as a string.

Matching an undated local review to an identical backup leaves its edit time unknown. Adopting the backup time would let a subsequent import clear the review using a deletion that may predate the local text.

The text-only option in [016](016-independent-export-elements.md) originally controlled artwork. `notebookShareParts` also replaces inline attachments with the same placeholder as clipboard export before the renderer looks up any files.

Compressed JPEG bytes give no reliable bound on decoded bitmap size. Restore and preview reject dimensions above 16,384 pixels per side or 64 million pixels in total. This leaves room for older photos larger than current picker output. Preview samples to the drawing rectangle and serializes synchronous canvas work so changing options during compression cannot allocate another canvas in parallel.

`restoreNotebookImages` handles each referenced ID once and reuses existing local files. Missing or unreadable photos keep their references so a later import can supply the original bytes. The import result reports skipped images alongside review conflicts. Valid attachments still use Base64 strings in both JSON and the Android companion inside `.mallib`.

## Evidence

`NotebookDataTest` reproduces a deletion across consecutive imports and exercises a mixed backup with a simulated decoder failure. `NotebookToolsTest` covers private inline photos, restoring photo export, sampling and size limits.
