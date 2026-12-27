# 066.019 — Remember export options

AniShelf stores one application-wide export profile in local preferences. Each change saves the profile immediately. Opening any long-image preview reads the latest profile, including after the app restarts. The profile covers style, tone, poster, logo, text-only mode, edit time, watch time, and watermark. A note with missing metadata omits that field while preserving the preference for other notes.

The preference is serialized as a single record. Unset fields use the previous export defaults, and malformed data falls back to those defaults. Android 0.2.9 uses version code 53.
