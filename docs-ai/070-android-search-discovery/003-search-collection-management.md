# 070.003 — Search collection management

- The source selector sits above the Material search field in the same layout and remains visible when suggestions expand. The type and language menus stay with the results and suggestions.
- TMDb cards display up to three lines of the overview returned with the search hit. Newly added whole works keep that overview for immediate local search. A separately added season can acquire its own overview through metadata refresh.
- Search result cards request TMDb's w185 posters for their 52–56 dp frames, through the shared Coil cache. Remote rows use stable media-type and TMDb-ID keys. Transfer and rendering speed still depend on the cache and network.
- From a search result, the collection sheet lists saved seasons by season number. Deleting the whole work includes all separately saved seasons linked to the same typed TMDb identity. Selecting a season targets only its separately saved records. The confirmation names the scope and counts affected library records. The repository removes the chosen records and associated data in one transaction. Imported entries without a TMDb identity can be managed individually in Library search.
