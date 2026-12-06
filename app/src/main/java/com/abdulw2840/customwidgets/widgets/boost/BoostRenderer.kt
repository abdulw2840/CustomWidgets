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
