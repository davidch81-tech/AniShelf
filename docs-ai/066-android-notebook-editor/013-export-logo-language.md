# 066.013 — Export logo language

Logo export fetches the TMDB image candidates without filtering away the original language. The device locale determines the preferred language. For Chinese, an explicit matching script or region ranks first, then a generic Chinese label, then the other Chinese script. TMDB can omit script and region, so a generic zh result is treated as Chinese with unspecified script.

A successfully decoded matching logo takes the place of the text title. When a compatible logo is unavailable, the renderer prefers an original-language logo and keeps the Chinese TMDB title when supplied, falling back to the saved work title. With no verified language data or with an image download failure, the title stays readable. Logo metadata is cached in memory by work and locale for the current app session.

Android 0.2.8.4 uses version code 47. Regression coverage exercises script preference, generic Chinese, same-language fallback, and original-language priority.
