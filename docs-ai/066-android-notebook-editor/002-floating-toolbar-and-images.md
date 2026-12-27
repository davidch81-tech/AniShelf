# 066.002 — Floating toolbar and compact images

## Decision

Use 总评 for the whole-work note and 分集记录 for episode notes in the notebook, episode screens, and statistics. Keep the existing backup and export field labels for compatibility.

The editor uses a floating toolbar with the add control on the left. The menu places image insertion first and labels the dialogue action according to the current paragraph. Formatting and undo remain one tap away.

An image is inserted after the paragraph with the cursor. Its thumbnail fits the source aspect ratio within a compact size, so portrait and landscape images use only the space they need. The image opens in a separate preview on tap. Removal lives in the image menu, which keeps the document from reserving a second row for each attachment.

## Validation

The Android unit suite covers insertion between paragraphs and cursor placement after the image reference. The debug build uses version name 0.2.1 and version code 36. Menu placement with a real keyboard and image sizing on a physical device remain to be checked.
