# 067.003 — Open destinations and poster controls

Work detail and library long press share `EntryOpenPlatforms`. The sheet uses the stored TMDb match to fetch social IDs when opened. Fetch failures have a local retry while title searches remain available. `TmdbSocialLinksTest` covers supported account URLs and omission of unsupported identifiers and malformed values.

Work image export follows the notebook image sheet. The preview gets the available space, optional controls start collapsed, and the export buttons have a stable footer. Icon-only caption placement choices use 48 dp targets with direction names and selection semantics. The same rendered image backs preview and export.
