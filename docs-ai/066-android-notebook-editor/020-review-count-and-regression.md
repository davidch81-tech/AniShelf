# 066.020 — Review header and regression build

The work notebook omits the redundant count next to the review group because it represents a single work-wide note. Counts remain visible for season and specials groups, which can contain multiple episode records. The page header still shows the overall count. Android 0.2.10 uses version code 54.

Debug lint flagged a direct flow read in the detail-to-notebook transition. The transition now observes the entry record with lifecycle-aware collection, so lint sees a proper state subscription and the notebook can still show the artwork while notes load. The final run passed 79 tests and reported zero lint errors and 30 warnings. ADB found no device or running emulator, so visual and device interaction checks remain pending.
