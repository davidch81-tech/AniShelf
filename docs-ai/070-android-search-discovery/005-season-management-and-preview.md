# 070.005 — Season management and search preview

Collected results have one Manage action. The season sheet lists saved and unsaved seasons together. Tapping an unsaved season adds it. Tapping a saved season opens confirmation. Whole-work removal also requires confirmation.

Removing a season from a collected whole series requires a loaded season catalog so the app can retain the other seasons. A Room transaction replaces the whole entry with individual season entries, reuses existing season records, and migrates their progress, episode notes, episode favorites and categories. For matching notes and episode overrides, the more recent record prevails. The whole-series review is kept on the first retained season. The selected season's library records are removed in the same transaction. A series ID that overlaps a movie ID does not affect that movie.

Trending cards, keyword results and suggestions open the same preview. The preview starts with available search or library metadata. TMDb details append credits in one localized request and provide backdrop or poster, country or region, production companies, cast and staff. The preview can open the full library detail when an entry exists.

[TV Series Details](https://developer.themoviedb.org/reference/tv-series-details) · [Movie Details](https://developer.themoviedb.org/reference/movie-details) · [Append to Response](https://developer.themoviedb.org/docs/append-to-response)
