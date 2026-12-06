package com.abdulw2840.customwidgets.widgets.vitals

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.widgets.WidgetCanvasUtils
import com.abdulw2840.customwidgets.widgets.WidgetMaterialYouPalette
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Adaptive Nothing OS / Monochrome / Material You Canvas renderer for System Vitals:
 * - 2x1 Pill: Battery ring + Temp/RAM/Storage headline & dot-matrix bars
 * - 2x2+ Card: Telemetry matrix with Battery (%, °C, W/mA), CPU/Thermal dots, RAM arc & Storage bar
 */
object VitalsRenderer {

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        boxWidthDp: Float,
        boxHeightDp: Float,
        waveProgress: Float = 1f,
        haloProgress: Float = 1f,
        pressScale: Float = 1f,
        maxDimPx: Int = 960,
    ): Bitmap {
        val isSquare = boxHeightDp >= 96f
        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            minWidthDp = 110f,
            minHeightDp = if (isSquare) 96f else 44f,
            maxDimPx = maxDimPx,
        )
        val w = bounds.widthPx.toFloat()
        val h = bounds.heightPx.toFloat()
        val d = bounds.density

        val bitmap = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scratch = WidgetCanvasUtils.scratch()

        val snap = VitalsController.readLocalSnapshot(context)
        val surface = WidgetCanvasUtils.resolveSurfaceColors(context, themeStyle)
        val fahrenheit = WidgetPrefs.isVitalsFahrenheit(context)
        val showPower = WidgetPrefs.isVitalsShowPower(context)
        val accent = resolveAccent(snap, themeStyle, surface.isDark, surface.palette)

        if (isSquare) {
            renderSquareCard(
                context = context,
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                snap = snap,
                fahrenheit = fahrenheit,
                showPower = showPower,
                waveProgress = waveProgress,
                haloProgress = haloProgress,
                pressScale = pressScale,
                surface = surface,
                accent = accent,
                scratch = scratch,
            )
        } else {
            renderPill(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                snap = snap,
                fahrenheit = fahrenheit,
                showPower = showPower,
                waveProgress = waveProgress,
                haloProgress = haloProgress,
                pressScale = pressScale,
                surface = surface,
                accent = accent,
                scratch = scratch,
            )
        }

        return bitmap
    }

    private fun renderPill(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        snap: VitalsController.VitalsSnapshot,
        fahrenheit: Boolean,
        showPower: Boolean,
        waveProgress: Float,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val pillRect = WidgetCanvasUtils.computePillRect(
            w = w,
            h = h,
            d = d,
            padH = 5f * d,
            maxPillHDp = 53f,
            maxWidthRatio = 3.16f,
            minWidthRatio = 2.50f,
            outRect = scratch.rectA,
        )
        val pillH = pillRect.height()

        canvas.save()
        canvas.scale(pressScale, pressScale, pillRect.centerX(), pillRect.centerY())
        WidgetCanvasUtils.drawRoundedSurface(canvas, pillRect, pillH / 2f, surface, d, scratch)

        val slotPad = 4.5f * d
        val orbDiameter = (pillH - slotPad * 2f).coerceAtLeast(18f * d)
        val orbRadius = orbDiameter / 2f
        val cy = pillRect.centerY()
        val gaugeCx = pillRect.left + slotPad + orbRadius

        drawBatteryOrb(
            canvas = canvas,
            cx = gaugeCx,
            cy = cy,
            radius = orbRadius - 2f * d,
            pct = snap.batteryPct,
            isCharging = snap.isCharging,
            waveProgress = waveProgress,
            haloProgress = haloProgress,
            d = d,
            surface = surface,
            accent = accent,
            scratch = scratch,
        )

        // Right-side micro telemetry dot matrix (5 vertical bars animating in a wave)
        val barsRight = pillRect.right - 12f * d
        val barsW = 24f * d
        val barsLeft = barsRight - barsW
        drawDotMatrixBars(
            canvas = canvas,
            left = barsLeft,
            cy = cy,
            width = barsW,
            height = pillH * 0.42f,
            fillRatio = snap.ramUsedPct / 100f,
            waveProgress = waveProgress,
            surface = surface,
            accent = accent,
            d = d,
            scratch = scratch,
        )

        val textLeft = gaugeCx + orbRadius + 7f * d
        val textMaxW = (barsLeft - 6f * d - textLeft).coerceAtLeast(28f * d)
        val tempStr = VitalsController.formatTemp(snap.socTempC ?: snap.batteryTempC, fahrenheit)
        val topLine = buildString {
            append(tempStr)
            if (snap.cpuMaxMhz > 0) {
                append(String.format(Locale.US, " • %.1fG", snap.cpuMaxMhz / 1000f))
            } else {
                append(" • ${snap.thermalLabel}")
            }
        }
        val powerTag = if (showPower && snap.batteryWatts != null && snap.isCharging) {
            String.format(Locale.US, "+%.0fW", snap.batteryWatts)
        } else {
            "RAM ${snap.ramUsedPct}%"
        }
        val subLine = "$powerTag • ${formatGb(snap.storageFreeBytes)} free"

        val titlePaint = scratch.textPaint
        titlePaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        titlePaint.textAlign = Paint.Align.LEFT
        titlePaint.color = surface.primaryText
        titlePaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = topLine,
            paint = titlePaint,
            maxWidth = textMaxW,
            preferredSize = pillH * 0.22f,
            minSize = pillH * 0.15f,
        )
        val tFm = titlePaint.fontMetrics
        val tH = tFm.descent - tFm.ascent

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = WidgetCanvasUtils.SANS_REGULAR
            textAlign = Paint.Align.LEFT
            color = surface.secondaryText
        }
        subPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = subLine,
            paint = subPaint,
            maxWidth = textMaxW,
            preferredSize = pillH * 0.18f,
            minSize = pillH * 0.14f,
        )
        val sFm = subPaint.fontMetrics
        val sH = sFm.descent - sFm.ascent
        val textTop = cy - (tH + sH + 1f * d) / 2f

        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(topLine, titlePaint, textMaxW),
            textLeft,
            textTop - tFm.ascent,
            titlePaint,
        )
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(subLine, subPaint, textMaxW),
            textLeft,
            textTop + tH + 1f * d - sFm.ascent,
            subPaint,
        )

        if (snap.hasRootTelemetry) {
            WidgetCanvasUtils.drawHashGlyph(
                canvas = canvas,
                cx = pillRect.right - 9f * d,
                cy = pillRect.top + 8f * d,
                size = 2.8f * d,
                color = ColorUtils.setAlphaComponent(accent, 195),
                strokeW = 0.95f * d,
                scratch = scratch,
            )
        }

        canvas.restore()
    }

    private fun renderSquareCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        snap: VitalsController.VitalsSnapshot,
        fahrenheit: Boolean,
        showPower: Boolean,
        waveProgress: Float,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val pad = 7f * d
        val cardRect = scratch.rectA.apply { set(pad, pad, w - pad, h - pad) }
        val cw = cardRect.width()
        val ch = cardRect.height()

        canvas.save()
        canvas.scale(pressScale, pressScale, cardRect.centerX(), cardRect.centerY())

        val cornerRadius = min(cw, ch) * 0.16f
        WidgetCanvasUtils.drawRoundedSurface(canvas, cardRect, cornerRadius, surface, d, scratch)

        scratch.fillPaint.shader = RadialGradient(
            cardRect.right - cw * 0.2f,
            cardRect.top + ch * 0.25f,
            min(cw, ch) * 0.44f,
            intArrayOf(
                ColorUtils.setAlphaComponent(accent, if (surface.isDark) 42 else 26),
                Color.TRANSPARENT,
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cardRect.right - cw * 0.2f, cardRect.top + ch * 0.25f, min(cw, ch) * 0.44f, scratch.fillPaint)
        scratch.fillPaint.shader = null

        val innerPad = (min(cw, ch) * 0.088f).coerceIn(8f * d, 14f * d)
        val headerPaint = scratch.textPaint
        headerPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        headerPaint.textSize = (ch * 0.080f).coerceIn(10f * d, 13f * d)
        headerPaint.color = surface.secondaryText
        headerPaint.textAlign = Paint.Align.LEFT
        val hFm = headerPaint.fontMetrics
        val headerY = cardRect.top + innerPad - hFm.ascent
        val headerMaxW = (cw - innerPad * 2f - 22f * d).coerceAtLeast(40f * d)
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(
                context.getString(R.string.vitals_widget_label),
                headerPaint,
                headerMaxW,
            ),
            cardRect.left + innerPad,
            headerY,
            headerPaint,
        )

        if (snap.hasRootTelemetry) {
            val badgeCx = cardRect.right - innerPad - 7f * d
            val badgeCy = cardRect.top + innerPad + (hFm.descent - hFm.ascent) / 2f
            WidgetCanvasUtils.drawRootHashBadge(
                canvas,
                badgeCx,
                badgeCy,
                7f * d,
                accent,
                surface.isDark,
                surface.palette,
                d,
                scratch,
            )
        }

        val contentTop = cardRect.top + innerPad + (hFm.descent - hFm.ascent) + 6f * d
        val bottomPad = innerPad
        val contentH = (cardRect.bottom - bottomPad - contentTop).coerceAtLeast(48f * d)
        val tileGap = 6f * d
        val topRowH = contentH * 0.56f
        val bottomRowH = contentH - topRowH - tileGap
        val halfW = (cw - innerPad * 2f - tileGap) / 2f

        // Top-Left Tile: Battery & Power
        val battTile = RectF(
            cardRect.left + innerPad,
            contentTop,
            cardRect.left + innerPad + halfW,
            contentTop + topRowH,
        )
        drawTileContainer(canvas, battTile, surface, d, scratch)
        val tempTxt = VitalsController.formatTemp(snap.batteryTempC, fahrenheit)
        val battSub = if (showPower && snap.batteryWatts != null && snap.currentMa != null) {
            if (snap.isCharging) {
                String.format(Locale.US, "+%.0fW • %s", snap.batteryWatts, tempTxt)
            } else {
                "${snap.currentMa}mA • $tempTxt"
            }
        } else {
            tempTxt
        }
        drawTelemetryTileText(
            canvas = canvas,
            tile = battTile,
            label = if (snap.isCharging) "CHARGING" else "BATTERY",
            value = "${snap.batteryPct}%",
            sub = battSub,
            accent = accent,
            surface = surface,
            d = d,
            scratch = scratch,
        )

        // Top-Right Tile: SoC Clock & Thermal Matrix
        val cpuTile = RectF(
            battTile.right + tileGap,
            contentTop,
            cardRect.right - innerPad,
            contentTop + topRowH,
        )
        drawTileContainer(canvas, cpuTile, surface, d, scratch)
        val cpuVal = if (snap.cpuMaxMhz > 0) {
            String.format(Locale.US, "%.2fG", snap.cpuMaxMhz / 1000f)
        } else {
            snap.thermalLabel
        }
        val socSub = snap.socTempC?.let {
            "SoC ${VitalsController.formatTemp(it, fahrenheit)}"
        } ?: "${snap.ramUsedPct}% RAM"
        drawTelemetryTileText(
            canvas = canvas,
            tile = cpuTile,
            label = if (snap.cpuMaxMhz > 0) "CPU PEAK" else "THERMAL",
            value = cpuVal,
            sub = socSub,
            accent = accent,
            surface = surface,
            d = d,
            scratch = scratch,
        )

        // Bottom Strip: Dual RAM + Storage Pill with Dot Matrix Wave
        val stripTile = RectF(
            cardRect.left + innerPad,
            battTile.bottom + tileGap,
            cardRect.right - innerPad,
            cardRect.bottom - bottomPad,
        )
        drawTileContainer(canvas, stripTile, surface, d, scratch)

        val stripCx = stripTile.centerX()
        val stripPad = 8f * d
        val barTop = stripTile.bottom - 9f * d
        val barH = 4f * d

        // Left half: RAM progress
        val ramW = (stripCx - stripTile.left - stripPad * 1.5f).coerceAtLeast(24f * d)
        drawMiniMetricBar(
            canvas = canvas,
            left = stripTile.left + stripPad,
            top = stripTile.top + 5f * d,
            barTop = barTop,
            width = ramW,
            barH = barH,
            label = "RAM ${snap.ramUsedPct}%",
            fraction = (snap.ramUsedPct / 100f) * waveProgress.coerceIn(0f, 1f),
            accent = accent,
            surface = surface,
            d = d,
            scratch = scratch,
        )

        // Right half: Storage free
        val diskW = (stripTile.right - stripCx - stripPad * 1.5f).coerceAtLeast(24f * d)
        drawMiniMetricBar(
            canvas = canvas,
            left = stripCx + stripPad * 0.5f,
            top = stripTile.top + 5f * d,
            barTop = barTop,
            width = diskW,
            barH = barH,
            label = "${formatGb(snap.storageFreeBytes)} free",
            fraction = (snap.storageUsedPct / 100f) * waveProgress.coerceIn(0f, 1f),
            accent = surface.palette?.secondary ?: accent,
            surface = surface,
            d = d,
            scratch = scratch,
        )

        if (haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 165).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(
                canvas = canvas,
                cx = cardRect.centerX(),
                cy = cardRect.centerY(),
                radius = min(cw, ch) * 0.48f + haloProgress * 4f * d,
                accentColor = accent,
                alpha = haloAlpha,
                density = d,
                scratch = scratch,
            )
        }

        canvas.restore()
    }

    private fun drawTileContainer(
        canvas: Canvas,
        rect: RectF,
        surface: WidgetCanvasUtils.SurfaceColors,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val radius = min(rect.width(), rect.height()) * 0.22f
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = ColorUtils.setAlphaComponent(
            surface.surfaceVariant,
            if (surface.isDark) 215 else 235,
        )
        canvas.drawRoundRect(rect, radius, radius, scratch.fillPaint)
    }

    private fun drawTelemetryTileText(
        canvas: Canvas,
        tile: RectF,
        label: String,
        value: String,
        sub: String,
        accent: Int,
        surface: WidgetCanvasUtils.SurfaceColors,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val inner = 7.5f * d
        val maxW = (tile.width() - inner * 2f).coerceAtLeast(24f * d)
        val p = scratch.textPaint
        p.textAlign = Paint.Align.LEFT

        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textSize = (tile.height() * 0.17f).coerceIn(7.5f * d, 9.5f * d)
        p.color = accent
        val lFm = p.fontMetrics
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(label, p, maxW),
            tile.left + inner,
            tile.top + inner - lFm.ascent,
            p,
        )

        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.color = surface.primaryText
        p.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = value,
            paint = p,
            maxWidth = maxW,
            preferredSize = (tile.height() * 0.34f).coerceIn(13f * d, 21f * d),
            minSize = 10f * d,
        )
        val vFm = p.fontMetrics
        val valBaseline = tile.centerY() - (vFm.ascent + vFm.descent) / 2f + 1.5f * d
        canvas.drawText(WidgetCanvasUtils.fitTextWithEllipsis(value, p, maxW), tile.left + inner, valBaseline, p)

        p.typeface = WidgetCanvasUtils.SANS_REGULAR
        p.color = surface.secondaryText
        p.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = sub,
            paint = p,
            maxWidth = maxW,
            preferredSize = (tile.height() * 0.18f).coerceIn(8f * d, 10.5f * d),
            minSize = 7f * d,
        )
        val sFm = p.fontMetrics
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(sub, p, maxW),
            tile.left + inner,
            tile.bottom - inner * 0.78f - sFm.descent,
            p,
        )
    }

    private fun drawMiniMetricBar(
        canvas: Canvas,
        left: Float,
        top: Float,
        barTop: Float,
        width: Float,
        barH: Float,
        label: String,
        fraction: Float,
        accent: Int,
        surface: WidgetCanvasUtils.SurfaceColors,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM
        p.textAlign = Paint.Align.LEFT
        p.color = surface.primaryText
        p.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = label,
            paint = p,
            maxWidth = width,
            preferredSize = 10f * d,
            minSize = 7.5f * d,
        )
        val fm = p.fontMetrics
        canvas.drawText(WidgetCanvasUtils.fitTextWithEllipsis(label, p, width), left, top - fm.ascent, p)

        val track = scratch.rectB.apply { set(left, barTop, left + width, barTop + barH) }
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = ColorUtils.setAlphaComponent(surface.outline, 75)
        canvas.drawRoundRect(track, barH / 2f, barH / 2f, scratch.fillPaint)

        val fillW = (width * fraction.coerceIn(0.06f, 1f))
        track.right = left + fillW
        scratch.fillPaint.color = accent
        canvas.drawRoundRect(track, barH / 2f, barH / 2f, scratch.fillPaint)
    }

    private fun drawBatteryOrb(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        pct: Int,
        isCharging: Boolean,
        waveProgress: Float,
        haloProgress: Float,
        d: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val strokeW = (radius * 0.22f).coerceIn(2.5f * d, 4.6f * d)
        val arcRect = scratch.rectB.apply {
            set(
                cx - radius + strokeW / 2f,
                cy - radius + strokeW / 2f,
                cx + radius - strokeW / 2f,
                cy + radius - strokeW / 2f,
            )
        }
        val trackPaint = scratch.strokePaint
        trackPaint.pathEffect = null
        trackPaint.strokeWidth = strokeW
        trackPaint.strokeCap = Paint.Cap.ROUND
        trackPaint.color = surface.surfaceVariant
        canvas.drawArc(arcRect, 135f, 270f, false, trackPaint)

        val animatedPct = (pct / 100f) * waveProgress.coerceIn(0f, 1f)
        trackPaint.color = accent
        canvas.drawArc(arcRect, 135f, 270f * animatedPct, false, trackPaint)

        if (haloProgress < 1f) {
            val alpha = ((1f - haloProgress) * 165).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(canvas, cx, cy, radius + haloProgress * 3f * d, accent, alpha, d, 1.4f * d, scratch)
        }

        val pctPaint = scratch.textPaint
        pctPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        pctPaint.textAlign = Paint.Align.CENTER
        pctPaint.textSize = (radius * 0.56f).coerceAtLeast(8.5f * d)
        pctPaint.color = surface.primaryText
        val fm = pctPaint.fontMetrics
        val label = if (isCharging) "+$pct" else "$pct%"
        canvas.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, pctPaint)
    }

    private fun drawDotMatrixBars(
        canvas: Canvas,
        left: Float,
        cy: Float,
        width: Float,
        height: Float,
        fillRatio: Float,
        waveProgress: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val cols = 4
        val dotR = 1.65f * d
        val stepX = width / cols
        val halfH = height / 2f
        val p = scratch.fillPaint
        p.shader = null
        for (c in 0 until cols) {
            val bx = left + stepX * (c + 0.5f)
            val normPos = c.toFloat() / cols
            val wavePulse = if (waveProgress < 1f) {
                abs(sin((waveProgress * PI * 2.0 + c * 0.7))).toFloat()
            } else {
                0.7f + 0.3f * sin(c * 1.1).toFloat()
            }
            val barH = (height * (0.35f + 0.65f * wavePulse)).coerceAtMost(height)
            p.color = if (normPos <= fillRatio) accent else ColorUtils.setAlphaComponent(surface.secondaryText, 95)
            val top = cy - barH / 2f
            val bottom = cy + barH / 2f
            val steps = 3
            for (s in 0 until steps) {
                val dy = top + (bottom - top) * (s.toFloat() / (steps - 1))
                canvas.drawCircle(bx, dy.coerceIn(cy - halfH, cy + halfH), dotR, p)
            }
        }
    }

    private fun resolveAccent(
        snap: VitalsController.VitalsSnapshot,
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
    ): Int {
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (isDark) Color.rgb(242, 243, 246) else Color.rgb(24, 25, 29)
        }
        if (palette != null) {
            return if (snap.batteryPct <= 20) palette.tertiary else palette.primary
        }
        return when {
            snap.batteryPct <= 20 -> Color.rgb(215, 25, 33)
            snap.isCharging -> Color.rgb(46, 178, 108)
            snap.batteryTempC >= 41f -> Color.rgb(235, 146, 32)
            else -> Color.rgb(52, 138, 242)
        }
    }

    private fun formatGb(bytes: Long): String {
        val gb = bytes / (1024f * 1024f * 1024f)
        return if (gb >= 10f) {
            String.format(Locale.US, "%.0f GB", gb)
        } else {
            String.format(Locale.US, "%.1f GB", gb)
        }
    }
}
