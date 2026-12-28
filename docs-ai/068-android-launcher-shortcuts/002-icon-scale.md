# 068.002 — Launcher icon scale

The 0.2.23 Pixel Launcher comparison showed the same circular container on AniShelf and Keep, about 120 px in diameter. AniShelf's symbols spanned about 26 px, compared with approximately 50–60 px for Keep. The 48-unit viewport had 12 units of extra padding on every side, on top of the padding applied by the launcher.

Android 0.2.24 uses a 24-unit viewport with the same 48 dp intrinsic size. This doubles the symbol scale before launcher normalization and preserves the four existing symbols.
