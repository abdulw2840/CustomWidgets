package com.customwidgets.app.widgets.designerclock

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.customwidgets.app.R
import java.util.TimeZone
import kotlin.math.abs

/**
 * Curated Designer Clock typography presets and World Clock city registry.
 */
object DesignerClockCatalog {

    enum class DesignerClockFont(
        val id: Int,
        val title: String,
        val styleTag: String,
        val fontRes: Int,
        val digitalLayoutRes: Int,
        val analogLayoutRes: Int,
        val worldLayoutRes: Int,
        val digitalScale: Float,
        val worldScale: Float,
        val dialScale: Float,
    ) {
        GOOGLE_SANS(
            id = 0,
            title = "Sans Modern",
            styleTag = "Normal • Clean Flex",
            fontRes = R.font.googlesansflex_variable,
            digitalLayoutRes = R.layout.dc_digital_google_sans,
            analogLayoutRes = R.layout.dc_analog_google_sans,
            worldLayoutRes = R.layout.dc_world_google_sans,
            digitalScale = 1.00f,
            worldScale = 1.00f,
            dialScale = 1.00f,
        ),
        OUTFIT(
            id = 1,
            title = "Minimal Neo",
            styleTag = "Geometric Sans",
            fontRes = R.font.outfit_variable,
            digitalLayoutRes = R.layout.dc_digital_outfit,
            analogLayoutRes = R.layout.dc_analog_outfit,
            worldLayoutRes = R.layout.dc_world_outfit,
            digitalScale = 1.00f,
            worldScale = 1.00f,
            dialScale = 1.00f,
        ),
        INSTRUMENT_SERIF(
            id = 2,
            title = "Editorial Serif",
            styleTag = "Magazine Fashion",
            fontRes = R.font.instrument_serif,
            digitalLayoutRes = R.layout.dc_digital_instrument,
            analogLayoutRes = R.layout.dc_analog_instrument,
            worldLayoutRes = R.layout.dc_world_instrument,
            digitalScale = 1.16f,
            worldScale = 1.12f,
            dialScale = 1.14f,
        ),
        DM_SERIF(
            id = 3,
            title = "Luxury Serif",
            styleTag = "High-Contrast Roman",
            fontRes = R.font.dm_serif_display,
            digitalLayoutRes = R.layout.dc_digital_dm_serif,
            analogLayoutRes = R.layout.dc_analog_dm_serif,
            worldLayoutRes = R.layout.dc_world_dm_serif,
            digitalScale = 1.02f,
            worldScale = 1.00f,
            dialScale = 1.04f,
        ),
        BEBAS_NEUE(
            id = 4,
            title = "Poster Condensed",
            styleTag = "Architectural Tall",
            fontRes = R.font.bebas_neue,
            digitalLayoutRes = R.layout.dc_digital_bebas,
            analogLayoutRes = R.layout.dc_analog_bebas,
            worldLayoutRes = R.layout.dc_world_bebas,
            digitalScale = 1.22f,
            worldScale = 1.14f,
            dialScale = 1.12f,
        ),
        SYNE(
            id = 5,
            title = "Sculptural Wide",
            styleTag = "Avant-Garde Designer",
            fontRes = R.font.syne_variable,
            digitalLayoutRes = R.layout.dc_digital_syne,
            analogLayoutRes = R.layout.dc_analog_syne,
            worldLayoutRes = R.layout.dc_world_syne,
            digitalScale = 0.88f,
            worldScale = 0.90f,
            dialScale = 0.94f,
        ),
        SPACE_MONO(
            id = 6,
            title = "Retro Mono",
            styleTag = "Swiss Brutalist",
            fontRes = R.font.space_mono_bold,
            digitalLayoutRes = R.layout.dc_digital_space_mono,
            analogLayoutRes = R.layout.dc_analog_space_mono,
            worldLayoutRes = R.layout.dc_world_space_mono,
            digitalScale = 0.84f,
            worldScale = 0.86f,
            dialScale = 0.90f,
        ),
        AUDIOWIDE(
            id = 7,
            title = "Cyber Tech",
            styleTag = "Futuristic Display",
            fontRes = R.font.audiowide_regular,
            digitalLayoutRes = R.layout.dc_digital_audiowide,
            analogLayoutRes = R.layout.dc_analog_audiowide,
            worldLayoutRes = R.layout.dc_world_audiowide,
            digitalScale = 0.82f,
            worldScale = 0.84f,
            dialScale = 0.88f,
        ),
        PACIFICO(
            id = 8,
            title = "Brush Script",
            styleTag = "Retro Signature",
            fontRes = R.font.pacifico_regular,
            digitalLayoutRes = R.layout.dc_digital_pacifico,
            analogLayoutRes = R.layout.dc_analog_pacifico,
            worldLayoutRes = R.layout.dc_world_pacifico,
            digitalScale = 0.92f,
            worldScale = 0.92f,
            dialScale = 0.95f,
        ),
        CAVEAT(
            id = 9,
            title = "Handwritten Ink",
            styleTag = "Casual Script",
            fontRes = R.font.caveat_variable,
            digitalLayoutRes = R.layout.dc_digital_caveat,
            analogLayoutRes = R.layout.dc_analog_caveat,
            worldLayoutRes = R.layout.dc_world_caveat,
            digitalScale = 1.12f,
            worldScale = 1.08f,
            dialScale = 1.08f,
        ),
        ;

        companion object {
            fun fromId(id: Int): DesignerClockFont =
                entries.firstOrNull { it.id == id } ?: GOOGLE_SANS
        }
    }

    fun loadTypeface(context: Context, font: DesignerClockFont): Typeface {
        return runCatching {
            ResourcesCompat.getFont(context, font.fontRes)
        }.getOrNull() ?: Typeface.DEFAULT
    }

    data class WorldCityOption(
        val zoneKey: String,
        val city: String,
        val code: String,
    )

    const val LOCAL_ZONE_KEY = "LOCAL"

    val WORLD_CITIES: List<WorldCityOption> = listOf(
        WorldCityOption(LOCAL_ZONE_KEY, "Local Time", "LOC"),
        WorldCityOption("America/New_York", "New York", "NYC"),
        WorldCityOption("Europe/London", "London", "LON"),
        WorldCityOption("Asia/Tokyo", "Tokyo", "TYO"),
        WorldCityOption("Asia/Dubai", "Dubai", "DXB"),
        WorldCityOption("Asia/Kolkata", "Mumbai", "MUM"),
        WorldCityOption("Europe/Paris", "Paris", "PAR"),
        WorldCityOption("Europe/Berlin", "Berlin", "BER"),
        WorldCityOption("Asia/Singapore", "Singapore", "SIN"),
        WorldCityOption("Asia/Seoul", "Seoul", "SEL"),
        WorldCityOption("Australia/Sydney", "Sydney", "SYD"),
        WorldCityOption("America/Los_Angeles", "Los Angeles", "LAX"),
        WorldCityOption("America/Chicago", "Chicago", "CHI"),
        WorldCityOption("America/Toronto", "Toronto", "YYZ"),
        WorldCityOption("America/Sao_Paulo", "São Paulo", "SAO"),
        WorldCityOption("Africa/Cairo", "Cairo", "CAI"),
        WorldCityOption("Europe/Istanbul", "Istanbul", "IST"),
        WorldCityOption("Asia/Riyadh", "Riyadh", "RUH"),
        WorldCityOption("Asia/Bangkok", "Bangkok", "BKK"),
        WorldCityOption("Asia/Shanghai", "Shanghai", "SHA"),
        WorldCityOption("Asia/Hong_Kong", "Hong Kong", "HKG"),
        WorldCityOption("Asia/Jakarta", "Jakarta", "JKT"),
        WorldCityOption("Pacific/Auckland", "Auckland", "AKL"),
        WorldCityOption("Europe/Zurich", "Zurich", "ZRH"),
        WorldCityOption("UTC", "UTC / GMT", "UTC"),
    )

    fun resolveTimeZone(zoneKey: String): TimeZone {
        if (zoneKey.isBlank() || zoneKey == LOCAL_ZONE_KEY) {
            return TimeZone.getDefault()
        }
        return TimeZone.getTimeZone(zoneKey)
    }

    fun resolveCityLabel(zoneKey: String): String {
        if (zoneKey.isBlank() || zoneKey == LOCAL_ZONE_KEY) {
            val defId = TimeZone.getDefault().id
            val leaf = defId.substringAfterLast('/').replace('_', ' ')
            return if (leaf.isNotBlank() && !leaf.equals("GMT", ignoreCase = true)) leaf else "Local"
        }
        WORLD_CITIES.firstOrNull { it.zoneKey == zoneKey }?.let { return it.city }
        return zoneKey.substringAfterLast('/').replace('_', ' ').ifBlank { zoneKey }
    }

    fun formatRelativeDiff(zoneKey: String, nowMs: Long = System.currentTimeMillis()): String {
        if (zoneKey.isBlank() || zoneKey == LOCAL_ZONE_KEY) {
            return TimeZone.getDefault().getDisplayName(false, TimeZone.SHORT)
        }
        val localTz = TimeZone.getDefault()
        val targetTz = resolveTimeZone(zoneKey)
        val diffMin = (targetTz.getOffset(nowMs) - localTz.getOffset(nowMs)) / 60_000
        if (diffMin == 0) return "Same"
        val sign = if (diffMin > 0) "+" else "-"
        val absMin = abs(diffMin)
        val hours = absMin / 60
        val mins = absMin % 60
        return if (mins == 0) "$sign${hours}h" else "$sign${hours}h${mins}m"
    }
}
