# 070.004 — Weekly animation shelves

The TMDb search page shows weekly animation shelves below the recent searches while the search field is collapsed and the query is blank. Settings → Search → Show Weekly Animation defaults to on. Turning it off hides the shelf and stops its requests. The Library source continues to show local search content.

- Use `/trending/tv/week` and `/trending/movie/week`. Keep the endpoint order after filtering for animation genre ID `16` and removing duplicate IDs within a media type. Each shelf requests up to four chart pages and displays up to 12 animated works. The type selector determines which endpoints are active. Search language localizes titles without restricting the original language.
- Keep a six-hour cache per media type and display language. Store successful empty responses. Keep expired data through failed refreshes, show the last update time, and allow retries. Retain the strongest available snapshot after a later-page failure and keep it eligible for refresh. A failure in one media type leaves the other shelf available.
- Poster cards open library details for whole works already collected. Uncollected and partially collected works open a preview that reuses the search collection actions.
- Discover with `sort_by=popularity.desc` ranks by overall popularity. A Japanese-animation Discover shelf can use `with_genres=16` and `with_original_language=ja` under its own popularity label.

[TMDb popularity and trending](https://developer.themoviedb.org/docs/popularity-and-trending) · [Trending TV](https://developer.themoviedb.org/reference/trending-tv) · [Trending Movies](https://developer.themoviedb.org/reference/trending-movies) · [Discover TV](https://developer.themoviedb.org/reference/discover-tv)
