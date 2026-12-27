# 064 — Android notebook

## Timeline

| Date | Change | Ref |
| --- | --- | --- |
| 2026-12-27 | Integrated the notebook into Android 0.2.0 development. Reworked the hero and added editor tools after reviewing the device screenshot. | Base `91f89509` |

## Outcome

The work notebook reuses the detail hero, bottom gradient and scroll-responsive navigation. The logo and count occupy a separate row beneath the artwork. Library results support grouped and individual views, excerpts, sorting and search. Work notes can open their associated episodes.

The editor exposes Images, Dialogue, Time and Tags as labeled controls. A one-time explanation appears on the first edit and remains accessible through Help. The platform picker and existing local attachment flow handle images. `notebookToolText` and `parseNotebookToolLine` keep quotes, optional quote times, standalone times and tags in the existing note text. Preview and saved notes render them as separate elements. Excerpts strip the storage markers and keep tags searchable across works.

Room 19 adds a nullable work-note edit timestamp. Legacy notes retain an unknown edit date. Android JSON and the Android companion in `.mallib` carry the new timestamp. Image references use the existing attachment representation.

## Evidence

`NotebookToolsTest` covers timed quotation formatting, existing heading and list excerpts, time validation and tag text. `NotebookDataTest` covers optional edit timestamps in backups. The Room 18-to-19 migration SQL was previously exercised against a temporary SQLite fixture containing work notes, episode notes and watch rows.

## Open issues

Time markers are textual references. Tags are searchable text and have no separate management screen. Other clients may display the stored markers as text. The new hero, onboarding, image picker and in-place upgrade still need device coverage.
