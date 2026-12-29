package dev.davidhua.anishelf

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.runtime.compositionLocalOf
import dev.davidhua.anishelf.widget.refreshWidgets
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class DisplayClock(val locale: Locale, val pattern: String) {
    val time: DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, locale)
    val monthDay: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 $pattern", locale)
    val full: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd $pattern", locale)
}

internal fun Context.displayClock(): DisplayClock {
    val locale = resources.configuration.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(this)) "Hm" else "hm"
    return DisplayClock(locale, DateFormat.getBestDateTimePattern(locale, skeleton))
}

internal val LocalDisplayClock = compositionLocalOf<DisplayClock> { error("Missing AniShelfTheme") }

internal fun AniShelfApp.observeClock() {
    contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.TIME_12_24), false,
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                container.clock.value = displayClock()
                refreshWidgets()
            }
        })
}
