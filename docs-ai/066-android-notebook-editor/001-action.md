# 066 — Android notebook editor implementation

The home entry and overview now use the same notebook name. The episode editor places the work, season, and episode in one expandable row. The top bar holds Save and the source-mode menu. A single row above the system keyboard holds heading, bold, italic, list, insertion, and undo controls. The document scrolls independently of those bars.

Timepoints at the start of a line and inline hashtags are styled from the typed text. Whole-line quotes, speaker-labelled dialogue, and whole-line italic phrases use dialogue presentation. Inline italics retain their emphasis styling. Cancelling inferred dialogue records an opt-out marker with the line, so the decision survives saving and reopening. These interpretations run in the presentation layer and keep the source text editable. Recognition is deferred while the input method is composing or the final line is still being typed.

The editor keeps the existing text storage and attachment references. Legacy quote, timepoint, and tag markers still render. Images remain visible in the document and Markdown source can be opened from the editor menu. No database migration is needed.

## Evidence

Android Debug assembled as 0.2.1 with version code 35. The unit suite passed, including regression coverage for timed italic dialogue, opting out, legacy note formatting and attachments, cursor offset bounds, and formatting the selected text.

## Open issues

Keyboard behavior, Chinese input method composition, and long-note scrolling still need device validation. The Android notebook screenshots and labels on the companion site should be checked against the new editor.
