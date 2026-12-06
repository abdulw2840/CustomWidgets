package com.abdulw2840.customwidgets.widgets.boost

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
import com.abdulw2840.customwidgets.root.RootRingerManager
import com.abdulw2840.customwidgets.widgets.WidgetCanvasUtils
import com.abdulw2840.customwidgets.widgets.WidgetMaterialYouPalette
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Adaptive Nothing OS / Monochrome / Material You Canvas renderer for the Boost & Clean widget.
 * Supports per-widget Auto (2x1 Pill / 2x2+ Card) and Circle shapes, minimal `#` root indicator,
 * auto-fitting freed text, breathing comet sweep when cleaning, and aligned outer grid borders.
 */
object BoostRenderer {

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        widgetId: Int = -1,
        boxWidthDp: Float,
        boxHeightDp: Float,
        displayPct: Int? = null,
        isCleaning: Boolean = false,
        sweepAngle: Float = 0f,
        sweepPhaseRad: Float = 0f,
        haloProgress: Float = 1f,
        pressScale: Float = 1f,
        headlineOverride: String? = null,
        maxDimPx: Int = 960,
    ): Bitmap {
        val mem = BoostController.readMemory(context)
        val pct = (displayPct ?: mem.usedPct).coerceIn(1, 99)
        val shapePref = WidgetPrefs.getBoostShape(context, widgetId)
        val isCircle = shapePref == WidgetPrefs.BOOST_SHAPE_CIRCLE
        val isSquare = !isCircle && boxHeightDp >= 96f

        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            minWidthDp = if (isCircle) 54f else 110f,
            minHeightDp = when {
                isCircle -> 54f
                isSquare -> 96f
                else -> 44f
            },
            maxDimPx = maxDimPx,
        )
        val w = bounds.widthPx.toFloat()
        val h = bounds.heightPx.toFloat()
        val d = bounds.density

        val bitmap = Bitmap.createBitmap(bounds.widthPx, bounds.heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scratch = WidgetCanvasUtils.scratch()

        val surface = WidgetCanvasUtils.resolveSurfaceColors(context, themeStyle)
        val isDark = surface.isDark
        val palette = surface.palette
        val isRootActive = WidgetPrefs.wasRootKnownGranted(context) ||
            RootRingerManager.get(context).getCachedRootState() == true

        val nowMs = System.currentTimeMillis()
        val lastSaved = WidgetPrefs.getBoostLastStatus(context)
        val celebrationActive = nowMs < WidgetPrefs.getBoostCelebrationUntil(context) &&
            lastSaved.isNotEmpty()
        val recentClean = nowMs - WidgetPrefs.getBoostLastTimestamp(context) < 45_000L
        val titleText = when {
            headlineOverride != null -> headlineOverride
            (celebrationActive || (!isCircle && recentClean)) && lastSaved.isNotEmpty() -> lastSaved
            else -> context.getString(R.string.boost_widget_label)
        }
        val subtitleText = "${BoostController.formatSizeShort(mem.availBytes)} free"

        val accentColor = resolveAccent(pct, themeStyle, isDark, palette)
        val orbGlyphColor = when {
            palette != null -> palette.onPrimary
            themeStyle == WidgetThemeStyle.MONOCHROME && isDark -> Color.rgb(20, 22, 26)
            else -> Color.WHITE
        }

        when {
            palette != null -> renderMaterialYou(
                context = context,
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isCircle = isCircle,
                isSquare = isSquare,
                isRootActive = isRootActive,
                showStatusHeadline = isCleaning || celebrationActive || headlineOverride != null,
                mem = mem,
                titleText = titleText,
                subtitleText = subtitleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                sweepPhaseRad = sweepPhaseRad,
                haloProgress = haloProgress,
                pressScale = pressScale,
                isDark = isDark,
                palette = palette,
                scratch = scratch,
            )

            isCircle -> renderCircle(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                showStatusHeadline = isCleaning || celebrationActive || headlineOverride != null,
                titleText = titleText,
                subtitleText = subtitleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                sweepPhaseRad = sweepPhaseRad,
                haloProgress = haloProgress,
                pressScale = pressScale,
                surface = surface,
                accentColor = accentColor,
                scratch = scratch,
            )

            isSquare -> renderSquareCard(
                context = context,
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                mem = mem,
                titleText = titleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                sweepPhaseRad = sweepPhaseRad,
                haloProgress = haloProgress,
                pressScale = pressScale,
                surface = surface,
                accentColor = accentColor,
                orbGlyphColor = orbGlyphColor,
                scratch = scratch,
            )

            else -> renderPill(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                titleText = titleText,
                subtitleText = subtitleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                sweepPhaseRad = sweepPhaseRad,
                haloProgress = haloProgress,
                pressScale = pressScale,
                surface = surface,
                accentColor = accentColor,
                orbGlyphColor = orbGlyphColor,
                scratch = scratch,
            )
        }

        return bitmap
    }

    /**
     * Pure Material 3 / Material You Expressive renderer for the Boost & Clean widget:
     * tonal surfaceContainer elevation, concentric nested primaryContainer tiles, triadic
     * primary/tertiary accents, expressive scallop medallions, and M3 track progress indicators.
     */
    private fun renderMaterialYou(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isCircle: Boolean,
        isSquare: Boolean,
        isRootActive: Boolean,
        showStatusHeadline: Boolean,
        mem: BoostController.MemorySnapshot,
        titleText: String,
        subtitleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        haloProgress: Float,
        pressScale: Float,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val useTertiary = isCleaning || pct >= 80
        val activeColor = if (useTertiary) palette.tertiary else palette.primary
        val onActiveColor = if (useTertiary) palette.onTertiary else palette.onPrimary

        when {
            isCircle -> renderMaterialYouCircle(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                showStatusHeadline = showStatusHeadline,
                titleText = titleText,
                subtitleText = subtitleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                sweepPhaseRad = sweepPhaseRad,
                haloProgress = haloProgress,
                pressScale = pressScale,
                isDark = isDark,
                palette = palette,
                activeColor = activeColor,
                onActiveColor = onActiveColor,
                scratch = scratch,
            )

            isSquare -> renderMaterialYouSquareCard(
                context = context,
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                mem = mem,
                titleText = titleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                haloProgress = haloProgress,
                pressScale = pressScale,
                isDark = isDark,
                palette = palette,
                activeColor = activeColor,
                onActiveColor = onActiveColor,
                scratch = scratch,
            )

            else -> renderMaterialYouPill(
                canvas = canvas,
                w = w,
                h = h,
                d = d,
                pct = pct,
                isRootActive = isRootActive,
                titleText = titleText,
                subtitleText = subtitleText,
                isCleaning = isCleaning,
                sweepAngle = sweepAngle,
                sweepPhaseRad = sweepPhaseRad,
                haloProgress = haloProgress,
                pressScale = pressScale,
                isDark = isDark,
                palette = palette,
                activeColor = activeColor,
                onActiveColor = onActiveColor,
                scratch = scratch,
            )
        }
    }

    private fun renderMaterialYouPill(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isRootActive: Boolean,
        titleText: String,
        subtitleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        haloProgress: Float,
        pressScale: Float,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette,
        activeColor: Int,
        onActiveColor: Int,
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
        val pLeft = pillRect.left
        val pTop = pillRect.top
        val pRight = pillRect.right
        val pBottom = pillRect.bottom
        val pillH = pillRect.height()
        val cy = pillRect.centerY()

        canvas.save()
        canvas.scale(pressScale, pressScale, pillRect.centerX(), cy)

        drawM3ContainerSurface(
            canvas = canvas,
            rect = scratch.rectA.apply { set(pLeft, pTop, pRight, pBottom) },
            cornerRadius = pillH / 2f,
            fillColor = palette.surfaceContainer,
            outlineColor = palette.outline,
            isDark = isDark,
            d = d,
            scratch = scratch,
        )

        val slotPad = 4.5f * d
        val orbDiameter = (pillH - slotPad * 2f).coerceAtLeast(18f * d)
        val orbRadius = orbDiameter / 2f

        // Left: Tonal primaryContainer medallion with rounded M3 ring & % readout
        val gaugeCx = pLeft + slotPad + orbRadius
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = palette.primaryContainer
        canvas.drawCircle(gaugeCx, cy, orbRadius - 1f * d, scratch.fillPaint)

        val ringR = (orbRadius - 3.6f * d).coerceAtLeast(7f * d)
        val ringStroke = (orbRadius * 0.17f).coerceIn(2.1f * d, 3.3f * d)
        val arcRect = scratch.rectB.apply {
            set(gaugeCx - ringR, cy - ringR, gaugeCx + ringR, cy + ringR)
        }
        drawM3OrbitalRing(
            canvas = canvas,
            arcRect = arcRect,
            strokeW = ringStroke,
            trackColor = ColorUtils.setAlphaComponent(palette.onPrimaryContainer, 36),
            activeColor = activeColor,
            pct = pct,
            isCleaning = isCleaning,
            sweepAngle = sweepAngle,
            sweepPhaseRad = sweepPhaseRad,
            startOffsetDeg = -90f,
            scratch = scratch,
        )

        val pctPaint = scratch.textPaint
        pctPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        pctPaint.textAlign = Paint.Align.CENTER
        pctPaint.color = palette.onPrimaryContainer
        pctPaint.textSize = (orbRadius * 0.56f).coerceIn(8.2f * d, 12.2f * d)
        val pFm = pctPaint.fontMetrics
        canvas.drawText("$pct%", gaugeCx, cy - (pFm.ascent + pFm.descent) / 2f, pctPaint)

        // Root `#` badge sits cleanly on shoulder of left gauge with container cutout ring
        if (isRootActive) {
            val badgeCx = gaugeCx + orbRadius * 0.72f
            val badgeCy = cy - orbRadius * 0.72f
            val badgeR = 5.1f * d
            scratch.fillPaint.color = palette.surfaceContainer
            canvas.drawCircle(badgeCx, badgeCy, badgeR + 1.3f * d, scratch.fillPaint)
            scratch.fillPaint.color = palette.tertiaryContainer
            canvas.drawCircle(badgeCx, badgeCy, badgeR, scratch.fillPaint)
            WidgetCanvasUtils.drawHashGlyph(
                canvas = canvas,
                cx = badgeCx,
                cy = badgeCy,
                size = badgeR * 0.48f,
                color = palette.onTertiaryContainer,
                strokeW = 0.95f * d,
                scratch = scratch,
            )
        }

        // Right: Rotating M3 Expressive 8-lobe Scallop action emblem
        val boostOrbCx = pRight - slotPad - orbRadius
        if (isCleaning || haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 145).roundToInt().coerceIn(0, 255)
            drawM3HaloRing(
                canvas = canvas,
                cx = boostOrbCx,
                cy = cy,
                radius = orbRadius * 0.95f + haloProgress * 3.2f * d,
                color = activeColor,
                alpha = haloAlpha,
                strokeW = 1.5f * d,
                scratch = scratch,
            )
        }
        WidgetCanvasUtils.drawExpressiveScallop(
            canvas = canvas,
            cx = boostOrbCx,
            cy = cy,
            baseRadius = orbRadius * 0.88f,
            fillColor = activeColor,
            lobes = 8,
            amplitudeRatio = 0.10f,
            rotationDeg = if (isCleaning) sweepAngle * 0.7f else 0f,
            scratch = scratch,
        )
        drawBoltGlyph(canvas, boostOrbCx, cy, orbRadius * 0.42f, onActiveColor, scratch)

        // Center: crisp M3 headline + free memory caption + slim M3 track bar
        val textLeft = gaugeCx + orbRadius + 8f * d
        val textRight = boostOrbCx - orbRadius - 7f * d
        val textMaxW = (textRight - textLeft).coerceAtLeast(24f * d)

        val titlePaint = scratch.textPaint
        titlePaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        titlePaint.textAlign = Paint.Align.LEFT
        titlePaint.color = palette.onSurface
        titlePaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = titleText,
            paint = titlePaint,
            maxWidth = textMaxW,
            preferredSize = pillH * 0.225f,
            minSize = pillH * 0.155f,
        )
        val fittedTitle = WidgetCanvasUtils.fitTextWithEllipsis(titleText, titlePaint, textMaxW)
        val tFm = titlePaint.fontMetrics
        val tH = tFm.descent - tFm.ascent

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = WidgetCanvasUtils.SANS_REGULAR
            textAlign = Paint.Align.LEFT
            textSize = pillH * 0.175f
            color = palette.onSurfaceVariant
        }
        val fittedSub = WidgetCanvasUtils.fitTextWithEllipsis(subtitleText, subPaint, textMaxW)
        val sFm = subPaint.fontMetrics
        val sH = sFm.descent - sFm.ascent

        val showTrack = pillH >= 40f * d && textMaxW >= 42f * d
        val barH = if (showTrack) 3.1f * d else 0f
        val barGap = if (showTrack) 3.4f * d else 0f
        val totalH = tH + 1f * d + sH + barGap + barH
        val stackTop = cy - totalH / 2f

        canvas.drawText(fittedTitle, textLeft, stackTop - tFm.ascent, titlePaint)
        canvas.drawText(fittedSub, textLeft, stackTop + tH + 1f * d - sFm.ascent, subPaint)

        if (showTrack) {
            WidgetCanvasUtils.drawM3TrackProgressBar(
                canvas = canvas,
                left = textLeft,
                top = stackTop + tH + 1f * d + sH + barGap,
                right = textRight - 1f * d,
                height = barH,
                fraction = pct / 100f,
                activeColor = activeColor,
                trackColor = palette.secondaryContainer,
                density = d,
                scratch = scratch,
            )
        }

        canvas.restore()
    }

    private fun renderMaterialYouSquareCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isRootActive: Boolean,
        mem: BoostController.MemorySnapshot,
        titleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        haloProgress: Float,
        pressScale: Float,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette,
        activeColor: Int,
        onActiveColor: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val pad = 7f * d
        val cardLeft = pad
        val cardTop = pad
        val cardRight = w - pad
        val cardBottom = h - pad
        val cw = cardRight - cardLeft
        val ch = cardBottom - cardTop
        val cardCx = (cardLeft + cardRight) / 2f
        val cardCy = (cardTop + cardBottom) / 2f

        canvas.save()
        canvas.scale(pressScale, pressScale, cardCx, cardCy)

        val outerCorner = min(min(cw, ch) * 0.22f, 28f * d)
        drawM3ContainerSurface(
            canvas = canvas,
            rect = scratch.rectA.apply { set(cardLeft, cardTop, cardRight, cardBottom) },
            cornerRadius = outerCorner,
            fillColor = palette.surfaceContainer,
            outlineColor = palette.outline,
            isDark = isDark,
            d = d,
            scratch = scratch,
        )

        val innerPad = (min(cw, ch) * 0.088f).coerceIn(8.5f * d, 13f * d)

        // Header row: clean M3 label on left + optional tertiaryContainer `#` pill on right
        val headerPaint = scratch.textPaint
        headerPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        headerPaint.textSize = (ch * 0.085f).coerceIn(10f * d, 12.5f * d)
        headerPaint.color = palette.onSurfaceVariant
        headerPaint.textAlign = Paint.Align.LEFT
        val hFm = headerPaint.fontMetrics
        val headerH = hFm.descent - hFm.ascent
        val headerMaxW = (cw - innerPad * 2f - if (isRootActive) 26f * d else 0f).coerceAtLeast(36f * d)
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(
                context.getString(R.string.boost_card_header),
                headerPaint,
                headerMaxW,
            ),
            cardLeft + innerPad,
            cardTop + innerPad - hFm.ascent,
            headerPaint,
        )

        if (isRootActive) {
            val pillH = (headerH + 3.2f * d).coerceIn(13f * d, 17f * d)
            val pillW = pillH * 1.48f
            val chipRight = cardRight - innerPad
            val chipCy = cardTop + innerPad + headerH / 2f
            val chipRect = scratch.rectB.apply {
                set(chipRight - pillW, chipCy - pillH / 2f, chipRight, chipCy + pillH / 2f)
            }
            scratch.fillPaint.shader = null
            scratch.fillPaint.color = palette.tertiaryContainer
            canvas.drawRoundRect(chipRect, pillH / 2f, pillH / 2f, scratch.fillPaint)
            WidgetCanvasUtils.drawHashGlyph(
                canvas = canvas,
                cx = chipRect.centerX(),
                cy = chipCy,
                size = pillH * 0.27f,
                color = palette.onTertiaryContainer,
                strokeW = 1.1f * d,
                scratch = scratch,
            )
        }

        // Bottom CTA coordinates stored in locals so drawM3TrackProgressBar can safely reuse scratch rects
        val btnH = (ch * 0.225f).coerceIn(27f * d, 38f * d)
        val btnLeft = cardLeft + innerPad
        val btnRight = cardRight - innerPad
        val btnBottom = cardBottom - innerPad
        val btnTop = btnBottom - btnH

        // Nested concentric tonal primaryContainer hero tile
        val heroLeft = btnLeft
        val heroRight = btnRight
        val heroTop = cardTop + innerPad + headerH + 5.5f * d
        val heroBottom = btnTop - 6.5f * d
        val heroH = (heroBottom - heroTop).coerceAtLeast(36f * d)
        val heroCorner = (outerCorner - innerPad * 0.65f).coerceIn(12f * d, 20f * d)

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = palette.primaryContainer
        val heroRect = scratch.rectB.apply { set(heroLeft, heroTop, heroRight, heroBottom) }
        canvas.drawRoundRect(heroRect, heroCorner, heroCorner, scratch.fillPaint)

        val hPad = (heroH * 0.14f).coerceIn(7f * d, 11f * d)
        val scallopR = min((heroRight - heroLeft) * 0.19f, (heroH - hPad * 1.15f) * 0.44f)
            .coerceIn(14f * d, 24f * d)
        val scallopCx = heroLeft + hPad + scallopR
        val scallopCy = (heroTop + heroBottom) / 2f

        if (isCleaning || haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 140).roundToInt().coerceIn(0, 255)
            drawM3HaloRing(
                canvas = canvas,
                cx = scallopCx,
                cy = scallopCy,
                radius = scallopR * 0.96f + haloProgress * 3.2f * d,
                color = activeColor,
                alpha = haloAlpha,
                strokeW = 1.5f * d,
                scratch = scratch,
            )
        }

        WidgetCanvasUtils.drawExpressiveScallop(
            canvas = canvas,
            cx = scallopCx,
            cy = scallopCy,
            baseRadius = scallopR * 0.90f,
            fillColor = activeColor,
            lobes = 8,
            amplitudeRatio = 0.095f,
            rotationDeg = if (isCleaning) sweepAngle * 0.65f else 0f,
            scratch = scratch,
        )

        val pctPaint = scratch.textPaint
        pctPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        pctPaint.textAlign = Paint.Align.CENTER
        pctPaint.color = onActiveColor
        pctPaint.textSize = (scallopR * 0.56f).coerceIn(8.5f * d, 13.5f * d)
        val pFm = pctPaint.fontMetrics
        canvas.drawText("$pct%", scallopCx, scallopCy - (pFm.ascent + pFm.descent) / 2f, pctPaint)

        // Hero right column: bold title + used/total readout + M3 track progress bar
        val colLeft = scallopCx + scallopR + 8.5f * d
        val colRight = heroRight - hPad
        val maxTextW = (colRight - colLeft).coerceAtLeast(30f * d)
        val usedStr = BoostController.formatSizeShort(mem.totalBytes - mem.availBytes)
        val totalStr = BoostController.formatSizeShort(mem.totalBytes)

        headerPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        headerPaint.color = palette.onPrimaryContainer
        headerPaint.textAlign = Paint.Align.LEFT
        headerPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = titleText,
            paint = headerPaint,
            maxWidth = maxTextW,
            preferredSize = (heroH * 0.23f).coerceIn(10.5f * d, 14f * d),
            minSize = 8.2f * d,
        )
        val fittedTitle = WidgetCanvasUtils.fitTextWithEllipsis(titleText, headerPaint, maxTextW)
        val mFm = headerPaint.fontMetrics
        val mH = mFm.descent - mFm.ascent

        val memLine = "$usedStr/$totalStr"
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = WidgetCanvasUtils.SANS_REGULAR
            color = ColorUtils.setAlphaComponent(palette.onPrimaryContainer, 210)
            textAlign = Paint.Align.LEFT
        }
        subPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = memLine,
            paint = subPaint,
            maxWidth = maxTextW,
            preferredSize = (heroH * 0.17f).coerceIn(9f * d, 11.5f * d),
            minSize = 7.6f * d,
        )
        val fittedSub = WidgetCanvasUtils.fitTextWithEllipsis(memLine, subPaint, maxTextW)
        val sFm = subPaint.fontMetrics
        val sH = sFm.descent - sFm.ascent

        val showBar = heroH >= 46f * d && maxTextW >= 38f * d
        val barH = if (showBar) 3.8f * d else 0f
        val barGap = if (showBar) 4.5f * d else 0f
        val totalStackH = mH + 1.5f * d + sH + barGap + barH
        val stackTop = scallopCy - totalStackH / 2f

        canvas.drawText(fittedTitle, colLeft, stackTop - mFm.ascent, headerPaint)
        canvas.drawText(fittedSub, colLeft, stackTop + mH + 1.5f * d - sFm.ascent, subPaint)

        if (showBar) {
            WidgetCanvasUtils.drawM3TrackProgressBar(
                canvas = canvas,
                left = colLeft,
                top = stackTop + mH + 1.5f * d + sH + barGap,
                right = colRight,
                height = barH,
                fraction = pct / 100f,
                activeColor = activeColor,
                trackColor = ColorUtils.setAlphaComponent(palette.onPrimaryContainer, 42),
                density = d,
                scratch = scratch,
            )
        }

        // Bottom M3 Filled Stadium Pill button
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = activeColor
        val btnRect = scratch.rectB.apply { set(btnLeft, btnTop, btnRight, btnBottom) }
        canvas.drawRoundRect(btnRect, btnH / 2f, btnH / 2f, scratch.fillPaint)

        headerPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        headerPaint.textSize = (btnH * 0.36f).coerceIn(10.5f * d, 13f * d)
        headerPaint.color = onActiveColor
        headerPaint.textAlign = Paint.Align.CENTER
        val bFm = headerPaint.fontMetrics
        val btnLabel = if (isCleaning) {
            context.getString(R.string.boost_cleaning)
        } else {
            context.getString(R.string.boost_action_label)
        }
        canvas.drawText(
            btnLabel,
            btnRect.centerX(),
            btnRect.centerY() - (bFm.ascent + bFm.descent) / 2f,
            headerPaint,
        )

        canvas.restore()
    }

    private fun renderMaterialYouCircle(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isRootActive: Boolean,
        showStatusHeadline: Boolean,
        titleText: String,
        subtitleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        haloProgress: Float,
        pressScale: Float,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette,
        activeColor: Int,
        onActiveColor: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val pad = 7f * d
        val diameter = (min(w, h) - pad * 2f).coerceAtLeast(36f * d)
        val r = diameter / 2f
        val cx = w / 2f
        val cy = h / 2f

        canvas.save()
        canvas.scale(pressScale, pressScale, cx, cy)

        // Outer M3 surfaceContainer disc
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = palette.surfaceContainer
        canvas.drawCircle(cx, cy, r, scratch.fillPaint)

        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 0.7f * d
        scratch.strokePaint.color = ColorUtils.setAlphaComponent(palette.outline, if (isDark) 44 else 32)
        canvas.drawCircle(cx, cy, r, scratch.strokePaint)

        // Full 360-deg M3 rounded orbital ring in safe outer annulus (never collides with scallop)
        val ringInset = (r * 0.12f).coerceIn(4f * d, 8.5f * d)
        val ringStroke = (r * 0.095f).coerceIn(2.8f * d, 5.2f * d)
        val ringR = r - ringInset
        val arcRect = scratch.rectB.apply { set(cx - ringR, cy - ringR, cx + ringR, cy + ringR) }
        drawM3OrbitalRing(
            canvas = canvas,
            arcRect = arcRect,
            strokeW = ringStroke,
            trackColor = ColorUtils.setAlphaComponent(palette.primary, if (isDark) 52 else 40),
            activeColor = activeColor,
            pct = pct,
            isCleaning = isCleaning,
            sweepAngle = sweepAngle,
            sweepPhaseRad = sweepPhaseRad,
            startOffsetDeg = -90f,
            scratch = scratch,
        )

        if (isCleaning || haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 145).roundToInt().coerceIn(0, 255)
            drawM3HaloRing(
                canvas = canvas,
                cx = cx,
                cy = cy,
                radius = r - 0.6f * d + haloProgress * 2.6f * d,
                color = activeColor,
                alpha = haloAlpha,
                strokeW = 1.6f * d,
                scratch = scratch,
            )
        }

        // Inner concentric 10-lobe Expressive Scallop primaryContainer medallion
        val medallionR = (ringR - ringStroke * 0.90f).coerceAtLeast(14f * d)
        WidgetCanvasUtils.drawExpressiveScallop(
            canvas = canvas,
            cx = cx,
            cy = cy,
            baseRadius = medallionR * 0.905f,
            fillColor = palette.primaryContainer,
            lobes = 10,
            amplitudeRatio = 0.068f,
            rotationDeg = if (isCleaning) sweepAngle * 0.45f else 0f,
            scratch = scratch,
        )

        // Root `#` tonal pill centered cleanly near upper scallop crest
        if (isRootActive && r >= 27f * d) {
            val chipH = (r * 0.16f).coerceIn(8.5f * d, 12.5f * d)
            val chipW = chipH * 1.42f
            val chipCy = cy - medallionR * 0.67f
            val chipRect = scratch.rectC.apply {
                set(cx - chipW / 2f, chipCy - chipH / 2f, cx + chipW / 2f, chipCy + chipH / 2f)
            }
            scratch.fillPaint.shader = null
            scratch.fillPaint.color = palette.tertiaryContainer
            canvas.drawRoundRect(chipRect, chipH / 2f, chipH / 2f, scratch.fillPaint)
            WidgetCanvasUtils.drawHashGlyph(
                canvas = canvas,
                cx = cx,
                cy = chipCy,
                size = chipH * 0.27f,
                color = palette.onTertiaryContainer,
                strokeW = (r * 0.026f).coerceIn(0.95f * d, 1.45f * d),
                scratch = scratch,
            )
        }

        // Center % / freed readout + free RAM subline inside safe medallion core
        val innerMaxW = (medallionR * 1.28f).coerceAtLeast(22f * d)
        val mainText = if (showStatusHeadline) titleText else "$pct%"
        val mainPaint = scratch.textPaint
        mainPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        mainPaint.textAlign = Paint.Align.CENTER
        mainPaint.color = palette.onPrimaryContainer

        val preferredMainSize = if (showStatusHeadline) {
            (r * 0.22f).coerceIn(8f * d, 13.5f * d)
        } else {
            (r * 0.37f).coerceIn(10.5f * d, 21f * d)
        }
        mainPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = mainText,
            paint = mainPaint,
            maxWidth = innerMaxW,
            preferredSize = preferredMainSize,
            minSize = 7.4f * d,
        )
        val mFm = mainPaint.fontMetrics
        val mH = mFm.descent - mFm.ascent
        val fittedMain = WidgetCanvasUtils.fitTextWithEllipsis(mainText, mainPaint, innerMaxW)

        if (r >= 34f * d) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = WidgetCanvasUtils.SANS_REGULAR
                textAlign = Paint.Align.CENTER
                color = ColorUtils.setAlphaComponent(palette.onPrimaryContainer, 205)
            }
            subPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
                text = subtitleText,
                paint = subPaint,
                maxWidth = innerMaxW,
                preferredSize = (r * 0.16f).coerceIn(7.2f * d, 10f * d),
                minSize = 6.4f * d,
            )
            val sFm = subPaint.fontMetrics
            val sH = sFm.descent - sFm.ascent
            val totalH = mH + sH + 1f * d
            val bandCy = cy - medallionR * 0.08f
            val topY = bandCy - totalH / 2f
            canvas.drawText(fittedMain, cx, topY - mFm.ascent, mainPaint)
            canvas.drawText(
                WidgetCanvasUtils.fitTextWithEllipsis(subtitleText, subPaint, innerMaxW),
                cx,
                topY + mH + 1f * d - sFm.ascent,
                subPaint,
            )
        } else {
            canvas.drawText(
                fittedMain,
                cx,
                cy - medallionR * 0.12f - (mFm.ascent + mFm.descent) / 2f,
                mainPaint,
            )
        }

        // Bottom M3 Filled Pill "Boost" button (no lightning icon)
        val boostLabel = "Boost"
        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textAlign = Paint.Align.CENTER
        p.textSize = (r * 0.175f).coerceIn(7.2f * d, 11.5f * d)
        val bFm = p.fontMetrics
        val boostCy = cy + medallionR * 0.58f
        if (r >= 30f * d) {
            val labelW = p.measureText(boostLabel)
            val pillW = (labelW + 12f * d).coerceAtMost(medallionR * 1.15f)
            val pillH = ((bFm.descent - bFm.ascent) + 4.5f * d).coerceAtLeast(10.5f * d)
            val pill = scratch.rectC.apply {
                set(cx - pillW / 2f, boostCy - pillH / 2f, cx + pillW / 2f, boostCy + pillH / 2f)
            }
            scratch.fillPaint.shader = null
            scratch.fillPaint.color = activeColor
            canvas.drawRoundRect(pill, pillH / 2f, pillH / 2f, scratch.fillPaint)
            p.color = onActiveColor
        } else {
            p.color = activeColor
        }
        canvas.drawText(boostLabel, cx, boostCy - (bFm.ascent + bFm.descent) / 2f, p)

        canvas.restore()
    }

    private fun drawM3ContainerSurface(
        canvas: Canvas,
        rect: RectF,
        cornerRadius: Float,
        fillColor: Int,
        outlineColor: Int,
        isDark: Boolean,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = fillColor
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, scratch.fillPaint)

        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 0.7f * d
        scratch.strokePaint.color = ColorUtils.setAlphaComponent(outlineColor, if (isDark) 44 else 32)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, scratch.strokePaint)
    }

    private fun drawM3OrbitalRing(
        canvas: Canvas,
        arcRect: RectF,
        strokeW: Float,
        trackColor: Int,
        activeColor: Int,
        pct: Int,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        startOffsetDeg: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val paint = scratch.strokePaint
        paint.pathEffect = null
        paint.strokeWidth = strokeW
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = trackColor
        canvas.drawArc(arcRect, startOffsetDeg, 360f, false, paint)

        if (isCleaning) {
            val cometSpan = 105f + 75f * abs(sin(sweepPhaseRad)).coerceIn(0f, 1f)
            paint.color = ColorUtils.setAlphaComponent(activeColor, 68)
            canvas.drawArc(arcRect, sweepAngle - 28f, cometSpan + 42f, false, paint)
            paint.color = activeColor
            canvas.drawArc(arcRect, sweepAngle, cometSpan, false, paint)
        } else {
            paint.color = activeColor
            canvas.drawArc(arcRect, startOffsetDeg, 360f * (pct / 100f), false, paint)
        }
    }

    private fun drawM3HaloRing(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
        alpha: Int,
        strokeW: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        if (alpha <= 4) return
        val p = scratch.strokePaint
        p.pathEffect = null
        p.strokeWidth = strokeW
        p.color = ColorUtils.setAlphaComponent(color, alpha)
        canvas.drawCircle(cx, cy, radius, p)
    }

    private fun renderPill(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isRootActive: Boolean,
        titleText: String,
        subtitleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accentColor: Int,
        orbGlyphColor: Int,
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
        drawRamRingGauge(
            canvas = canvas,
            cx = gaugeCx,
            cy = cy,
            radius = orbRadius - 2f * d,
            pct = pct,
            isCleaning = isCleaning,
            sweepAngle = sweepAngle,
            sweepPhaseRad = sweepPhaseRad,
            haloProgress = haloProgress,
            d = d,
            surface = surface,
            accentColor = accentColor,
            scratch = scratch,
        )

        val boostOrbCx = pillRect.right - slotPad - orbRadius
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = accentColor
        canvas.drawCircle(boostOrbCx, cy, orbRadius - 1f * d, scratch.fillPaint)

        if (isCleaning || haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 195).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(
                canvas = canvas,
                cx = boostOrbCx,
                cy = cy,
                radius = orbRadius + haloProgress * 3.4f * d,
                accentColor = accentColor,
                alpha = haloAlpha,
                density = d,
                scratch = scratch,
            )
        }
        drawBoltGlyph(canvas, boostOrbCx, cy, orbRadius * 0.44f, orbGlyphColor, scratch)

        val textLeft = gaugeCx + orbRadius + 7f * d
        val textRight = boostOrbCx - orbRadius - 5f * d
        val textMaxW = (textRight - textLeft).coerceAtLeast(24f * d)

        val titlePaint = scratch.textPaint
        titlePaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        titlePaint.textAlign = Paint.Align.LEFT
        titlePaint.color = surface.primaryText
        titlePaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = titleText,
            paint = titlePaint,
            maxWidth = textMaxW,
            preferredSize = pillH * 0.23f,
            minSize = pillH * 0.16f,
        )
        val fittedTitle = WidgetCanvasUtils.fitTextWithEllipsis(titleText, titlePaint, textMaxW)
        val tFm = titlePaint.fontMetrics
        val tH = tFm.descent - tFm.ascent

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = WidgetCanvasUtils.SANS_REGULAR
            textAlign = Paint.Align.LEFT
            textSize = pillH * 0.185f
            color = surface.secondaryText
        }
        val fittedSub = WidgetCanvasUtils.fitTextWithEllipsis(subtitleText, subPaint, textMaxW)
        val sFm = subPaint.fontMetrics
        val sH = sFm.descent - sFm.ascent
        val gap = 1f * d
        val textTop = cy - (tH + sH + gap) / 2f

        canvas.drawText(fittedTitle, textLeft, textTop - tFm.ascent, titlePaint)
        canvas.drawText(fittedSub, textLeft, textTop + tH + gap - sFm.ascent, subPaint)

        if (isRootActive) {
            WidgetCanvasUtils.drawHashGlyph(
                canvas = canvas,
                cx = pillRect.centerX() + (textMaxW * 0.42f).coerceAtMost(24f * d),
                cy = pillRect.top + 8f * d,
                size = 3.2f * d,
                color = ColorUtils.setAlphaComponent(accentColor, 205),
                strokeW = 1.0f * d,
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
        pct: Int,
        isRootActive: Boolean,
        mem: BoostController.MemorySnapshot,
        titleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accentColor: Int,
        orbGlyphColor: Int,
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

        val orbR = min(cw, ch) * 0.40f
        scratch.fillPaint.shader = RadialGradient(
            cardRect.centerX(),
            cardRect.top + ch * 0.40f,
            orbR,
            intArrayOf(
                ColorUtils.setAlphaComponent(accentColor, if (surface.isDark) 48 else 32),
                Color.TRANSPARENT,
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cardRect.centerX(), cardRect.top + ch * 0.40f, orbR, scratch.fillPaint)
        scratch.fillPaint.shader = null

        val innerPad = (min(cw, ch) * 0.09f).coerceIn(9f * d, 14f * d)
        val headerPaint = scratch.textPaint
        headerPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        headerPaint.textSize = (ch * 0.082f).coerceIn(10f * d, 13f * d)
        headerPaint.color = surface.secondaryText
        headerPaint.textAlign = Paint.Align.LEFT
        val hFm = headerPaint.fontMetrics
        val headerTextY = cardRect.top + innerPad - hFm.ascent
        val headerMaxW = (cw - innerPad * 2f - 22f * d).coerceAtLeast(40f * d)
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(
                context.getString(R.string.boost_card_header),
                headerPaint,
                headerMaxW,
            ),
            cardRect.left + innerPad,
            headerTextY,
            headerPaint,
        )

        if (isRootActive) {
            val badgeCx = cardRect.right - innerPad - 7f * d
            val badgeCy = cardRect.top + innerPad + (hFm.descent - hFm.ascent) / 2f
            WidgetCanvasUtils.drawRootHashBadge(
                canvas,
                badgeCx,
                badgeCy,
                7.5f * d,
                accentColor,
                surface.isDark,
                surface.palette,
                d,
                scratch,
            )
        }

        val btnH = (ch * 0.23f).coerceIn(28f * d, 38f * d)
        val btnRect = scratch.rectB.apply {
            set(
                cardRect.left + innerPad,
                cardRect.bottom - innerPad - btnH,
                cardRect.right - innerPad,
                cardRect.bottom - innerPad,
            )
        }

        val heroTop = cardRect.top + innerPad + (hFm.descent - hFm.ascent) + 4f * d
        val heroBottom = btnRect.top - 5f * d
        val heroH = (heroBottom - heroTop).coerceAtLeast(34f * d)
        val gaugeR = min(cw * 0.20f, heroH * 0.39f).coerceIn(15.5f * d, 26f * d)
        val gaugeCx = cardRect.left + innerPad + gaugeR + 1f * d
        val gaugeCy = (heroTop + heroBottom) / 2f

        drawRamRingGauge(
            canvas = canvas,
            cx = gaugeCx,
            cy = gaugeCy,
            radius = gaugeR,
            pct = pct,
            isCleaning = isCleaning,
            sweepAngle = sweepAngle,
            sweepPhaseRad = sweepPhaseRad,
            haloProgress = haloProgress,
            d = d,
            surface = surface,
            accentColor = accentColor,
            scratch = scratch,
        )

        val textX = gaugeCx + gaugeR + 8f * d
        val maxTextW = (cardRect.right - innerPad - textX).coerceAtLeast(36f * d)
        val usedStr = BoostController.formatSizeShort(mem.totalBytes - mem.availBytes)
        val totalStr = BoostController.formatSizeShort(mem.totalBytes)

        headerPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        headerPaint.color = surface.primaryText
        headerPaint.textAlign = Paint.Align.LEFT
        headerPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = titleText,
            paint = headerPaint,
            maxWidth = maxTextW,
            preferredSize = (heroH * 0.22f).coerceIn(11f * d, 14.5f * d),
            minSize = 8.5f * d,
        )
        val fittedTitle = WidgetCanvasUtils.fitTextWithEllipsis(titleText, headerPaint, maxTextW)
        val mFm = headerPaint.fontMetrics
        val mH = mFm.descent - mFm.ascent

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = WidgetCanvasUtils.SANS_REGULAR
            color = surface.secondaryText
            textAlign = Paint.Align.LEFT
        }
        val memLine = "$usedStr/$totalStr"
        subPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = memLine,
            paint = subPaint,
            maxWidth = maxTextW,
            preferredSize = (heroH * 0.165f).coerceIn(9.5f * d, 12f * d),
            minSize = 8f * d,
        )
        val fittedSub = WidgetCanvasUtils.fitTextWithEllipsis(memLine, subPaint, maxTextW)
        val sFm = subPaint.fontMetrics
        val sH = sFm.descent - sFm.ascent

        val stackTop = gaugeCy - (mH + sH + 2f * d) / 2f
        canvas.drawText(fittedTitle, textX, stackTop - mFm.ascent, headerPaint)
        canvas.drawText(fittedSub, textX, stackTop + mH + 2f * d - sFm.ascent, subPaint)

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = accentColor
        canvas.drawRoundRect(btnRect, btnH / 2f, btnH / 2f, scratch.fillPaint)

        headerPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        headerPaint.textSize = (btnH * 0.36f).coerceIn(10.5f * d, 13f * d)
        headerPaint.color = orbGlyphColor
        headerPaint.textAlign = Paint.Align.CENTER
        val bFm = headerPaint.fontMetrics
        val btnLabel = if (isCleaning) {
            context.getString(R.string.boost_cleaning)
        } else {
            context.getString(R.string.boost_action_label)
        }
        canvas.drawText(
            btnLabel,
            btnRect.centerX(),
            btnRect.centerY() - (bFm.ascent + bFm.descent) / 2f,
            headerPaint,
        )

        canvas.restore()
    }

    private fun renderCircle(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        pct: Int,
        isRootActive: Boolean,
        showStatusHeadline: Boolean,
        titleText: String,
        subtitleText: String,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accentColor: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val pad = 7f * d
        val diameter = (min(w, h) - pad * 2f).coerceAtLeast(36f * d)
        val r = diameter / 2f
        val cx = w / 2f
        val cy = h / 2f

        canvas.save()
        canvas.scale(pressScale, pressScale, cx, cy)

        scratch.fillPaint.shader = null
        scratch.fillPaint.color = surface.surface
        canvas.drawCircle(cx, cy, r, scratch.fillPaint)

        scratch.fillPaint.shader = RadialGradient(
            cx,
            cy,
            r * 0.92f,
            intArrayOf(
                ColorUtils.setAlphaComponent(accentColor, if (surface.isDark) 44 else 28),
                Color.TRANSPARENT,
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r * 0.92f, scratch.fillPaint)
        scratch.fillPaint.shader = null

        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 1f * d
        scratch.strokePaint.color = surface.outline
        canvas.drawCircle(cx, cy, r, scratch.strokePaint)

        // Closed full 360-deg orbital ring so spinning sweep glides smoothly with zero overlaps
        val ringInset = (r * 0.13f).coerceIn(4f * d, 9f * d)
        val ringStroke = (r * 0.10f).coerceIn(2.8f * d, 5.5f * d)
        val ringR = r - ringInset
        val arcRect = scratch.rectB.apply { set(cx - ringR, cy - ringR, cx + ringR, cy + ringR) }

        val trackPaint = scratch.strokePaint
        trackPaint.pathEffect = null
        trackPaint.strokeWidth = ringStroke
        trackPaint.strokeCap = Paint.Cap.ROUND
        trackPaint.color = surface.surfaceVariant
        canvas.drawArc(arcRect, -90f, 360f, false, trackPaint)

        if (isCleaning) {
            val cometSpan = 105f + 75f * abs(sin(sweepPhaseRad)).coerceIn(0f, 1f)
            trackPaint.color = ColorUtils.setAlphaComponent(accentColor, 64)
            canvas.drawArc(arcRect, sweepAngle - 28f, cometSpan + 42f, false, trackPaint)
            trackPaint.color = accentColor
            canvas.drawArc(arcRect, sweepAngle, cometSpan, false, trackPaint)
        } else {
            trackPaint.color = accentColor
            canvas.drawArc(arcRect, -90f, 360f * (pct / 100f), false, trackPaint)
        }

        if (isCleaning || haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 185).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(
                canvas = canvas,
                cx = cx,
                cy = cy,
                radius = r + haloProgress * 3.2f * d,
                accentColor = accentColor,
                alpha = haloAlpha,
                density = d,
                scratch = scratch,
            )
        }

        // Top `#` mark positioned cleanly near upper inner rim when Root active
        val showTopHash = isRootActive && r >= 27f * d
        if (showTopHash) {
            WidgetCanvasUtils.drawHashGlyph(
                canvas = canvas,
                cx = cx,
                cy = cy - ringR * 0.65f,
                size = (r * 0.095f).coerceIn(3.0f * d, 4.8f * d),
                color = accentColor,
                strokeW = (r * 0.028f).coerceIn(1.0f * d, 1.6f * d),
                scratch = scratch,
            )
        }

        // Center text stack inside safe band above bottom "Boost" label
        val innerMaxW = (ringR * 1.38f).coerceAtLeast(24f * d)
        val mainText = if (showStatusHeadline) titleText else "$pct%"
        val mainPaint = scratch.textPaint
        mainPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        mainPaint.textAlign = Paint.Align.CENTER
        mainPaint.color = surface.primaryText

        val preferredMainSize = if (showStatusHeadline) {
            (r * 0.25f).coerceIn(8.5f * d, 14.5f * d)
        } else {
            (r * 0.44f).coerceIn(11.5f * d, 24f * d)
        }
        mainPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
            text = mainText,
            paint = mainPaint,
            maxWidth = innerMaxW,
            preferredSize = preferredMainSize,
            minSize = 7.6f * d,
        )
        val mFm = mainPaint.fontMetrics
        val mH = mFm.descent - mFm.ascent
        val fittedMain = WidgetCanvasUtils.fitTextWithEllipsis(mainText, mainPaint, innerMaxW)

        if (r >= 30f * d) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = WidgetCanvasUtils.SANS_REGULAR
                textAlign = Paint.Align.CENTER
                color = surface.secondaryText
            }
            subPaint.textSize = WidgetCanvasUtils.computeFitTextSize(
                text = subtitleText,
                paint = subPaint,
                maxWidth = innerMaxW,
                preferredSize = (r * 0.18f).coerceIn(7.5f * d, 10.5f * d),
                minSize = 6.6f * d,
            )
            val sFm = subPaint.fontMetrics
            val sH = sFm.descent - sFm.ascent
            val totalH = mH + sH + 1f * d
            val bandCy = cy - ringR * 0.08f
            val topY = bandCy - totalH / 2f
            canvas.drawText(fittedMain, cx, topY - mFm.ascent, mainPaint)
            canvas.drawText(
                WidgetCanvasUtils.fitTextWithEllipsis(subtitleText, subPaint, innerMaxW),
                cx,
                topY + mH + 1f * d - sFm.ascent,
                subPaint,
            )
        } else {
            canvas.drawText(
                fittedMain,
                cx,
                cy - ringR * 0.14f - (mFm.ascent + mFm.descent) / 2f,
                mainPaint,
            )
        }

        // Bottom crisp "Boost" label inside closed ring (replaces bolt)
        val boostLabel = "Boost"
        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textAlign = Paint.Align.CENTER
        p.textSize = (r * 0.185f).coerceIn(7.5f * d, 12f * d)
        val bFm = p.fontMetrics
        val boostCy = cy + ringR * 0.56f
        if (r >= 32f * d) {
            val labelW = p.measureText(boostLabel)
            val pillW = (labelW + 12f * d).coerceAtMost(ringR * 1.1f)
            val pillH = ((bFm.descent - bFm.ascent) + 4.5f * d).coerceAtLeast(11f * d)
            val pill = scratch.rectC.apply {
                set(cx - pillW / 2f, boostCy - pillH / 2f, cx + pillW / 2f, boostCy + pillH / 2f)
            }
            scratch.fillPaint.shader = null
            scratch.fillPaint.color = surface.palette?.primaryContainer
                ?: ColorUtils.setAlphaComponent(accentColor, if (surface.isDark) 52 else 36)
            canvas.drawRoundRect(pill, pillH / 2f, pillH / 2f, scratch.fillPaint)
            p.color = surface.palette?.onPrimaryContainer ?: accentColor
        } else {
            p.color = accentColor
        }
        canvas.drawText(boostLabel, cx, boostCy - (bFm.ascent + bFm.descent) / 2f, p)

        canvas.restore()
    }

    private fun drawRamRingGauge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        pct: Int,
        isCleaning: Boolean,
        sweepAngle: Float,
        sweepPhaseRad: Float,
        haloProgress: Float,
        d: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accentColor: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val strokeW = (radius * 0.22f).coerceIn(2.5f * d, 4.8f * d)
        val arcRect = scratch.rectC.apply {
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

        if (isCleaning) {
            val arcSpan = 105f + 65f * abs(sin(sweepPhaseRad)).coerceIn(0f, 1f)
            trackPaint.color = ColorUtils.setAlphaComponent(accentColor, 64)
            canvas.drawArc(arcRect, sweepAngle - 24f, arcSpan + 36f, false, trackPaint)
            trackPaint.color = accentColor
            canvas.drawArc(arcRect, sweepAngle, arcSpan, false, trackPaint)
        } else {
            trackPaint.color = accentColor
            canvas.drawArc(arcRect, 135f, 270f * (pct / 100f), false, trackPaint)
        }

        if (haloProgress < 1f) {
            val haloAlpha = ((1f - haloProgress) * 165).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(
                canvas = canvas,
                cx = cx,
                cy = cy,
                radius = radius + haloProgress * 3f * d,
                accentColor = accentColor,
                alpha = haloAlpha,
                density = d,
                strokeWidth = 1.4f * d,
                scratch = scratch,
            )
        }

        val pctPaint = scratch.textPaint
        pctPaint.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        pctPaint.textAlign = Paint.Align.CENTER
        pctPaint.textSize = (radius * 0.56f).coerceAtLeast(8.5f * d)
        pctPaint.color = surface.primaryText
        val fm = pctPaint.fontMetrics
        canvas.drawText("$pct%", cx, cy - (fm.ascent + fm.descent) / 2f, pctPaint)
    }

    private fun drawBoltGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        WidgetCanvasUtils.drawVectorIcon(
            canvas = canvas,
            srcPath = WidgetCanvasUtils.PATH_BOLT,
            cx = cx,
            cy = cy,
            sizePx = r * 2.15f,
            color = color,
            scratch = scratch,
        )
    }

    private fun resolveAccent(
        pct: Int,
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
    ): Int {
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (isDark) Color.rgb(242, 243, 246) else Color.rgb(24, 25, 29)
        }
        if (palette != null) {
            return if (pct >= 80) palette.tertiary else palette.primary
        }
        return when {
            pct >= 80 -> Color.rgb(215, 25, 33)
            pct >= 62 -> Color.rgb(235, 146, 32)
            else -> Color.rgb(46, 158, 91)
        }
    }
}
