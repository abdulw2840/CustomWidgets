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
 * High-contrast Nothing OS / Material You Bento Canvas renderer for System Vitals:
 * - 2x1 Pill: Battery orbital gauge + hardware metrics + sunken 4x3 dot-matrix LED meter
 * - 2x2+ Dashboard: Hero twin circular gauges (Battery %/W/°C + SoC CPU MHz/Thermal/Dots)
 *   above a hairline-bordered Memory Ring + Storage module with animated radar-cascade sweep.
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
                themeStyle = themeStyle,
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

        drawOrbitalGauge(
            canvas = canvas,
            cx = gaugeCx,
            cy = cy,
            radius = orbRadius - 1.8f * d,
            fraction = (snap.batteryPct / 100f) * waveProgress.coerceIn(0f, 1.05f),
            centerText = "${snap.batteryPct}%",
            showBolt = snap.isCharging,
            haloProgress = haloProgress,
            d = d,
            surface = surface,
            accent = accent,
            scratch = scratch,
        )

        // Sunken Nothing dot-matrix equalizer capsule on the right end
        val matrixW = 30f * d
        val matrixH = pillH * 0.56f
        val matrixRect = RectF(
            pillRect.right - 9f * d - matrixW,
            cy - matrixH / 2f,
            pillRect.right - 9f * d,
            cy + matrixH / 2f,
        )
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = surface.surfaceVariant
        canvas.drawRoundRect(matrixRect, matrixH / 2f, matrixH / 2f, scratch.fillPaint)
        drawDotMatrixBars(
            canvas = canvas,
            left = matrixRect.left + 5f * d,
            cy = cy,
            width = matrixW - 10f * d,
            height = matrixH * 0.56f,
            fillRatio = snap.ramUsedPct / 100f,
            waveProgress = waveProgress,
            surface = surface,
            accent = accent,
            d = d,
            scratch = scratch,
        )

        val textLeft = gaugeCx + orbRadius + 7f * d
        val textMaxW = (matrixRect.left - 6f * d - textLeft).coerceAtLeast(28f * d)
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
        val subLine = "$powerTag • ${formatGb(snap.storageFreeBytes)}"

        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textAlign = Paint.Align.LEFT
        p.color = surface.primaryText
        p.textSize = WidgetCanvasUtils.computeFitTextSize(topLine, p, textMaxW, pillH * 0.22f, pillH * 0.15f)
        val tFm = p.fontMetrics
        val tH = tFm.descent - tFm.ascent

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = WidgetCanvasUtils.SANS_REGULAR
            textAlign = Paint.Align.LEFT
            color = surface.secondaryText
        }
        subPaint.textSize = WidgetCanvasUtils.computeFitTextSize(subLine, subPaint, textMaxW, pillH * 0.18f, pillH * 0.14f)
        val sFm = subPaint.fontMetrics
        val sH = sFm.descent - sFm.ascent
        val textTop = cy - (tH + sH + 1f * d) / 2f

        canvas.drawText(WidgetCanvasUtils.fitTextWithEllipsis(topLine, p, textMaxW), textLeft, textTop - tFm.ascent, p)
        canvas.drawText(WidgetCanvasUtils.fitTextWithEllipsis(subLine, subPaint, textMaxW), textLeft, textTop + tH + 1f * d - sFm.ascent, subPaint)

        if (snap.hasRootTelemetry) {
            WidgetCanvasUtils.drawHashGlyph(
                canvas = canvas,
                cx = matrixRect.right - 2f * d,
                cy = pillRect.top + 8f * d,
                size = 2.8f * d,
                color = ColorUtils.setAlphaComponent(accent, 200),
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
        themeStyle: WidgetThemeStyle,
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

        // Twin radial backlight ambiance behind the two hero telemetry dials
        val secondaryAccent = resolveSecondaryAccent(themeStyle, surface, accent)
        scratch.fillPaint.shader = RadialGradient(
            cardRect.left + cw * 0.28f,
            cardRect.top + ch * 0.36f,
            min(cw, ch) * 0.42f,
            intArrayOf(ColorUtils.setAlphaComponent(accent, if (surface.isDark) 40 else 24), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cardRect.left + cw * 0.28f, cardRect.top + ch * 0.36f, min(cw, ch) * 0.42f, scratch.fillPaint)

        scratch.fillPaint.shader = RadialGradient(
            cardRect.right - cw * 0.26f,
            cardRect.top + ch * 0.34f,
            min(cw, ch) * 0.40f,
            intArrayOf(ColorUtils.setAlphaComponent(secondaryAccent, if (surface.isDark) 34 else 20), Color.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cardRect.right - cw * 0.26f, cardRect.top + ch * 0.34f, min(cw, ch) * 0.40f, scratch.fillPaint)
        scratch.fillPaint.shader = null

        val innerPad = (min(cw, ch) * 0.082f).coerceIn(8f * d, 13f * d)

        // Header Row: Chip icon + System Vitals + Thermal status capsule + Root # badge
        val headerH = (ch * 0.105f).coerceIn(14f * d, 19f * d)
        val headerCy = cardRect.top + innerPad + headerH / 2f
        val iconSize = headerH * 0.85f
        WidgetCanvasUtils.drawVectorIcon(
            canvas = canvas,
            srcPath = WidgetCanvasUtils.PATH_CPU_CHIP,
            cx = cardRect.left + innerPad + iconSize / 2f,
            cy = headerCy,
            sizePx = iconSize,
            color = accent,
            scratch = scratch,
        )

        var rightCursor = cardRect.right - innerPad
        if (snap.hasRootTelemetry) {
            val badgeR = 6.5f * d
            WidgetCanvasUtils.drawRootHashBadge(
                canvas,
                rightCursor - badgeR,
                headerCy,
                badgeR,
                accent,
                surface.isDark,
                surface.palette,
                d,
                scratch,
            )
            rightCursor -= badgeR * 2f + 4f * d
        }

        // Thermal badge pill on top right
        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textSize = (headerH * 0.56f).coerceIn(7.8f * d, 10.5f * d)
        val thermText = snap.socTempC?.let {
            VitalsController.formatTemp(it, fahrenheit)
        } ?: snap.thermalLabel
        val badgeTextW = p.measureText(thermText)
        val badgeW = badgeTextW + 10f * d
        val badgeH = headerH * 0.92f
        val thermPill = RectF(rightCursor - badgeW, headerCy - badgeH / 2f, rightCursor, headerCy + badgeH / 2f)
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = ColorUtils.setAlphaComponent(secondaryAccent, if (surface.isDark) 42 else 28)
        canvas.drawRoundRect(thermPill, badgeH / 2f, badgeH / 2f, scratch.fillPaint)
        p.textAlign = Paint.Align.CENTER
        p.color = secondaryAccent
        val bFm = p.fontMetrics
        canvas.drawText(thermText, thermPill.centerX(), thermPill.centerY() - (bFm.ascent + bFm.descent) / 2f, p)

        val titleLeft = cardRect.left + innerPad + iconSize + 5f * d
        val titleMaxW = (thermPill.left - 5f * d - titleLeft).coerceAtLeast(30f * d)
        p.textAlign = Paint.Align.LEFT
        p.textSize = (headerH * 0.72f).coerceIn(9.5f * d, 13f * d)
        p.color = surface.primaryText
        val hFm = p.fontMetrics
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(context.getString(R.string.vitals_widget_label), p, titleMaxW),
            titleLeft,
            headerCy - (hFm.ascent + hFm.descent) / 2f,
            p,
        )

        // Content grid geometry
        val contentTop = cardRect.top + innerPad + headerH + 6f * d
        val contentBottom = cardRect.bottom - innerPad
        val contentH = (contentBottom - contentTop).coerceAtLeast(52f * d)
        val tileGap = 6f * d
        val topRowH = contentH * 0.64f
        val halfW = (cw - innerPad * 2f - tileGap) / 2f

        // HERO BENTO 1 (Left): Battery Orbital Ring + Power/Temp sub-pill
        val battTile = RectF(cardRect.left + innerPad, contentTop, cardRect.left + innerPad + halfW, contentTop + topRowH)
        drawBentoModuleCard(canvas, battTile, accent, surface, d, scratch)
        val battRingR = min(battTile.width() * 0.34f, battTile.height() * 0.30f).coerceIn(13f * d, 24f * d)
        val battRingCy = battTile.top + battTile.height() * 0.41f
        drawOrbitalGauge(
            canvas = canvas,
            cx = battTile.centerX(),
            cy = battRingCy,
            radius = battRingR,
            fraction = (snap.batteryPct / 100f) * waveProgress.coerceIn(0f, 1.05f),
            centerText = "${snap.batteryPct}%",
            showBolt = snap.isCharging,
            haloProgress = 1f,
            d = d,
            surface = surface,
            accent = accent,
            scratch = scratch,
        )
        val tempTxt = VitalsController.formatTemp(snap.batteryTempC, fahrenheit)
        val battFoot = if (showPower && snap.batteryWatts != null && snap.currentMa != null) {
            if (snap.isCharging) {
                String.format(Locale.US, "+%.0fW • %s", snap.batteryWatts, tempTxt)
            } else {
                "${snap.currentMa}mA • $tempTxt"
            }
        } else {
            tempTxt
        }
        drawModuleCaption(canvas, battTile, "Battery", battFoot, accent, surface, d, scratch)

        // HERO BENTO 2 (Right): SoC Clock / Thermal Orbital Ring + Dot-Matrix Equalizer
        val cpuTile = RectF(battTile.right + tileGap, contentTop, cardRect.right - innerPad, contentTop + topRowH)
        drawBentoModuleCard(canvas, cpuTile, secondaryAccent, surface, d, scratch)
        val cpuFraction = if (snap.cpuMaxMhz > 0) {
            (snap.cpuMaxMhz / 3200f).coerceIn(0.15f, 1f)
        } else {
            ((snap.batteryTempC - 20f) / 30f).coerceIn(0.20f, 0.95f)
        }
        val cpuVal = if (snap.cpuMaxMhz > 0) {
            String.format(Locale.US, "%.1fG", snap.cpuMaxMhz / 1000f)
        } else {
            snap.thermalLabel
        }
        drawOrbitalGauge(
            canvas = canvas,
            cx = cpuTile.centerX(),
            cy = battRingCy,
            radius = battRingR,
            fraction = cpuFraction * waveProgress.coerceIn(0f, 1.05f),
            centerText = cpuVal,
            showBolt = false,
            haloProgress = 1f,
            d = d,
            surface = surface,
            accent = secondaryAccent,
            scratch = scratch,
        )
        val cpuCaption = if (snap.cpuMaxMhz > 0) "${snap.cpuMaxMhz} MHz" else "Thermal State"
        drawModuleCaption(canvas, cpuTile, "Processor", cpuCaption, secondaryAccent, surface, d, scratch)

        // BOTTOM TELEMETRY DOCK: RAM mini-gauge + Storage bar
        val dockTile = RectF(cardRect.left + innerPad, battTile.bottom + tileGap, cardRect.right - innerPad, contentBottom)
        drawBentoModuleCard(canvas, dockTile, accent, surface, d, scratch)

        val midX = dockTile.centerX()
        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 0.8f * d
        scratch.strokePaint.color = ColorUtils.setAlphaComponent(surface.outline, 80)
        canvas.drawLine(midX, dockTile.top + 6f * d, midX, dockTile.bottom - 6f * d, scratch.strokePaint)

        // Left half of Dock: RAM Ring + free GB
        val ramR = (dockTile.height() * 0.34f).coerceIn(8.5f * d, 14f * d)
        val ramCx = dockTile.left + 10f * d + ramR
        drawMiniDonut(
            canvas = canvas,
            cx = ramCx,
            cy = dockTile.centerY(),
            radius = ramR,
            fraction = (snap.ramUsedPct / 100f) * waveProgress.coerceIn(0f, 1.05f),
            accent = accent,
            surface = surface,
            d = d,
            scratch = scratch,
        )
        val ramTextX = ramCx + ramR + 6f * d
        val ramTextMaxW = (midX - 5f * d - ramTextX).coerceAtLeast(22f * d)
        drawDockMetricText(
            canvas = canvas,
            x = ramTextX,
            cy = dockTile.centerY(),
            maxW = ramTextMaxW,
            top = "RAM ${snap.ramUsedPct}%",
            sub = "${formatGb(snap.ramFreeBytes)} free",
            dockH = dockTile.height(),
            surface = surface,
            d = d,
            scratch = scratch,
        )

        // Right half of Dock: Storage chip + segmented bar
        val diskIconSize = (dockTile.height() * 0.40f).coerceIn(10f * d, 15f * d)
        val diskIconCx = midX + 8f * d + diskIconSize / 2f
        WidgetCanvasUtils.drawVectorIcon(
            canvas = canvas,
            srcPath = WidgetCanvasUtils.PATH_STORAGE,
            cx = diskIconCx,
            cy = dockTile.centerY(),
            sizePx = diskIconSize,
            color = secondaryAccent,
            scratch = scratch,
        )
        val diskTextX = diskIconCx + diskIconSize / 2f + 5f * d
        val diskTextMaxW = (dockTile.right - 8f * d - diskTextX).coerceAtLeast(22f * d)
        drawDockMetricText(
            canvas = canvas,
            x = diskTextX,
            cy = dockTile.centerY() - 2f * d,
            maxW = diskTextMaxW,
            top = "${formatGb(snap.storageFreeBytes)} free",
            sub = "",
            dockH = dockTile.height(),
            surface = surface,
            d = d,
            scratch = scratch,
        )
        val barTop = dockTile.centerY() + 4f * d
        val barH = 3.6f * d
        val barRect = scratch.rectB.apply { set(diskTextX, barTop, dockTile.right - 9f * d, barTop + barH) }
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = ColorUtils.setAlphaComponent(surface.outline, 75)
        canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, scratch.fillPaint)
        barRect.right = barRect.left + (dockTile.right - 9f * d - barRect.left) * ((snap.storageUsedPct / 100f) * waveProgress.coerceIn(0.08f, 1f))
        scratch.fillPaint.color = secondaryAccent
        canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, scratch.fillPaint)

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

    private fun drawBentoModuleCard(
        canvas: Canvas,
        rect: RectF,
        accent: Int,
        surface: WidgetCanvasUtils.SurfaceColors,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val radius = min(rect.width(), rect.height()) * 0.20f
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = ColorUtils.setAlphaComponent(
            surface.surfaceVariant,
            if (surface.isDark) 210 else 230,
        )
        canvas.drawRoundRect(rect, radius, radius, scratch.fillPaint)

        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 0.85f * d
        scratch.strokePaint.color = ColorUtils.blendARGB(
            surface.outline,
            ColorUtils.setAlphaComponent(accent, 75),
            0.35f,
        )
        canvas.drawRoundRect(rect, radius, radius, scratch.strokePaint)
    }

    private fun drawModuleCaption(
        canvas: Canvas,
        tile: RectF,
        title: String,
        subtitle: String,
        accent: Int,
        surface: WidgetCanvasUtils.SurfaceColors,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val maxW = (tile.width() - 10f * d).coerceAtLeast(24f * d)
        val p = scratch.textPaint
        p.textAlign = Paint.Align.CENTER

        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.color = accent
        p.textSize = WidgetCanvasUtils.computeFitTextSize(title, p, maxW, (tile.height() * 0.14f).coerceIn(7.5f * d, 9.8f * d), 6.8f * d)
        val tFm = p.fontMetrics
        canvas.drawText(title, tile.centerX(), tile.top + 6f * d - tFm.ascent, p)

        p.typeface = WidgetCanvasUtils.SANS_REGULAR
        p.color = surface.secondaryText
        p.textSize = WidgetCanvasUtils.computeFitTextSize(subtitle, p, maxW, (tile.height() * 0.155f).coerceIn(7.8f * d, 10.5f * d), 6.8f * d)
        val sFm = p.fontMetrics
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(subtitle, p, maxW),
            tile.centerX(),
            tile.bottom - 5.5f * d - sFm.descent,
            p,
        )
    }

    private fun drawDockMetricText(
        canvas: Canvas,
        x: Float,
        cy: Float,
        maxW: Float,
        top: String,
        sub: String,
        dockH: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val p = scratch.textPaint
        p.textAlign = Paint.Align.LEFT
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.color = surface.primaryText
        p.textSize = WidgetCanvasUtils.computeFitTextSize(top, p, maxW, (dockH * 0.28f).coerceIn(8.5f * d, 11.5f * d), 7f * d)
        val tFm = p.fontMetrics

        if (sub.isEmpty()) {
            canvas.drawText(WidgetCanvasUtils.fitTextWithEllipsis(top, p, maxW), x, cy - (tFm.ascent + tFm.descent) / 2f, p)
        } else {
            val sPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = WidgetCanvasUtils.SANS_REGULAR
                textAlign = Paint.Align.LEFT
                color = surface.secondaryText
            }
            sPaint.textSize = WidgetCanvasUtils.computeFitTextSize(sub, sPaint, maxW, (dockH * 0.24f).coerceIn(7.5f * d, 10f * d), 6.5f * d)
            val sFm = sPaint.fontMetrics
            val totalH = (tFm.descent - tFm.ascent) + (sFm.descent - sFm.ascent) + 1f * d
            val topY = cy - totalH / 2f
            canvas.drawText(WidgetCanvasUtils.fitTextWithEllipsis(top, p, maxW), x, topY - tFm.ascent, p)
            canvas.drawText(
                WidgetCanvasUtils.fitTextWithEllipsis(sub, sPaint, maxW),
                x,
                topY + (tFm.descent - tFm.ascent) + 1f * d - sFm.ascent,
                sPaint,
            )
        }
    }

    private fun drawOrbitalGauge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        fraction: Float,
        centerText: String,
        showBolt: Boolean,
        haloProgress: Float,
        d: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val strokeW = (radius * 0.20f).coerceIn(2.4f * d, 4.4f * d)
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
        trackPaint.color = ColorUtils.setAlphaComponent(surface.outline, 90)
        canvas.drawArc(arcRect, 125f, 290f, false, trackPaint)

        trackPaint.color = accent
        canvas.drawArc(arcRect, 125f, 290f * fraction.coerceIn(0f, 1f), false, trackPaint)

        if (haloProgress < 1f) {
            val alpha = ((1f - haloProgress) * 170).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(canvas, cx, cy, radius + haloProgress * 3f * d, accent, alpha, d, 1.4f * d, scratch)
        }

        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textAlign = Paint.Align.CENTER
        p.color = surface.primaryText
        p.textSize = WidgetCanvasUtils.computeFitTextSize(
            centerText,
            p,
            radius * 1.40f,
            (radius * 0.56f).coerceAtLeast(8.2f * d),
            6.8f * d,
        )
        val fm = p.fontMetrics
        canvas.drawText(centerText, cx, cy - (fm.ascent + fm.descent) / 2f, p)

        if (showBolt) {
            WidgetCanvasUtils.drawVectorIcon(
                canvas = canvas,
                srcPath = WidgetCanvasUtils.PATH_BOLT,
                cx = cx,
                cy = cy + radius * 0.78f,
                sizePx = (radius * 0.44f).coerceIn(6f * d, 11f * d),
                color = accent,
                scratch = scratch,
            )
        }
    }

    private fun drawMiniDonut(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        fraction: Float,
        accent: Int,
        surface: WidgetCanvasUtils.SurfaceColors,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val strokeW = (radius * 0.24f).coerceIn(2f * d, 3.2f * d)
        val rect = scratch.rectB.apply {
            set(cx - radius + strokeW / 2f, cy - radius + strokeW / 2f, cx + radius - strokeW / 2f, cy + radius - strokeW / 2f)
        }
        val s = scratch.strokePaint
        s.pathEffect = null
        s.strokeWidth = strokeW
        s.strokeCap = Paint.Cap.ROUND
        s.color = ColorUtils.setAlphaComponent(surface.outline, 95)
        canvas.drawArc(rect, -90f, 360f, false, s)
        s.color = accent
        canvas.drawArc(rect, -90f, 360f * fraction.coerceIn(0f, 1f), false, s)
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
        val rows = 3
        val dotR = 1.45f * d
        val stepX = width / cols
        val stepY = height / (rows - 1).coerceAtLeast(1)
        val p = scratch.fillPaint
        p.shader = null
        for (c in 0 until cols) {
            val bx = left + stepX * (c + 0.5f)
            val normPos = (c + 0.5f) / cols
            val waveLit = if (waveProgress < 1f) {
                abs(sin(waveProgress * PI * 2.0 - c * 0.55)).toFloat() > 0.35f
            } else {
                normPos <= fillRatio
            }
            p.color = if (waveLit) accent else ColorUtils.setAlphaComponent(surface.secondaryText, 85)
            for (r in 0 until rows) {
                val dy = cy - height / 2f + stepY * r
                canvas.drawCircle(bx, dy, dotR, p)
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

    private fun resolveSecondaryAccent(
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        primaryAccent: Int,
    ): Int {
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (surface.isDark) Color.rgb(210, 214, 224) else Color.rgb(58, 62, 72)
        }
        return surface.palette?.secondary ?: primaryAccent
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
