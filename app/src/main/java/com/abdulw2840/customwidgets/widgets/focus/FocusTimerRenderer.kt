package com.abdulw2840.customwidgets.widgets.focus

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
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Adaptive Nothing OS / Monochrome / Material You Canvas renderer for Focus Timer.
 * Works alongside live Google Sans Flex Chronometer overlay when running, and draws crisp
 * static duration typography when paused/idle in Pill, Square Card, or Circle shapes.
 */
object FocusTimerRenderer {

    data class RenderedFocus(
        val bitmap: Bitmap,
        val primaryTextColor: Int,
        val chronoTextSp: Float,
        val chronoPadLeftPx: Int,
        val chronoPadTopPx: Int,
        val chronoPadRightPx: Int,
        val chronoPadBottomPx: Int,
        val touchIsVertical: Boolean,
    )

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        widgetId: Int,
        state: FocusTimerController.FocusState,
        boxWidthDp: Float,
        boxHeightDp: Float,
        haloProgress: Float = 1f,
        pressScale: Float = 1f,
        maxDimPx: Int = 960,
    ): RenderedFocus {
        val isCircle = WidgetPrefs.getFocusShape(context, widgetId) == WidgetPrefs.SHAPE_CIRCLE
        val isSquare = !isCircle && boxHeightDp >= 96f

        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            minWidthDp = if (isCircle) 58f else 110f,
            minHeightDp = when {
                isCircle -> 58f
                isSquare -> 96f
                else -> 44f
            },
            maxDimPx = maxDimPx,
        )
        val bmpW = bounds.widthPx
        val bmpH = bounds.heightPx
        val d = bounds.density

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scratch = WidgetCanvasUtils.scratch()
        val surface = WidgetCanvasUtils.resolveSurfaceColors(context, themeStyle)
        val accent = resolveAccent(state, themeStyle, surface.isDark, surface.palette)

        val progress = if (state.totalMs > 0L) {
            (state.remainingMs.toFloat() / state.totalMs.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        val phaseLabel = context.getString(
            if (state.isBreakPhase) R.string.focus_phase_break else R.string.focus_phase_focus,
        )
        val timeText = FocusTimerController.formatDuration(state.remainingMs)

        val invScale = 1f / bounds.scaleDown

        val chronoRect = RectF()
        val chronoSp: Float
        val touchVertical: Boolean

        when {
            isCircle -> {
                touchVertical = true
                chronoSp = renderCircle(
                    canvas = canvas,
                    w = bmpW.toFloat(),
                    h = bmpH.toFloat(),
                    d = d,
                    state = state,
                    progress = progress,
                    phaseLabel = phaseLabel,
                    timeText = timeText,
                    haloProgress = haloProgress,
                    pressScale = pressScale,
                    surface = surface,
                    accent = accent,
                    scratch = scratch,
                    outChronoRect = chronoRect,
                )
            }

            isSquare -> {
                touchVertical = true
                chronoSp = renderSquareCard(
                    canvas = canvas,
                    w = bmpW.toFloat(),
                    h = bmpH.toFloat(),
                    d = d,
                    state = state,
                    progress = progress,
                    phaseLabel = phaseLabel,
                    timeText = timeText,
                    haloProgress = haloProgress,
                    pressScale = pressScale,
                    surface = surface,
                    accent = accent,
                    scratch = scratch,
                    outChronoRect = chronoRect,
                )
            }

            else -> {
                touchVertical = false
                chronoSp = renderPill(
                    canvas = canvas,
                    w = bmpW.toFloat(),
                    h = bmpH.toFloat(),
                    d = d,
                    state = state,
                    progress = progress,
                    phaseLabel = phaseLabel,
                    timeText = timeText,
                    haloProgress = haloProgress,
                    pressScale = pressScale,
                    surface = surface,
                    accent = accent,
                    scratch = scratch,
                    outChronoRect = chronoRect,
                )
            }
        }

        return RenderedFocus(
            bitmap = bitmap,
            primaryTextColor = surface.primaryText,
            chronoTextSp = chronoSp.coerceIn(11f, 28f),
            chronoPadLeftPx = (chronoRect.left * invScale).roundToInt().coerceAtLeast(0),
            chronoPadTopPx = (chronoRect.top * invScale).roundToInt().coerceAtLeast(0),
            chronoPadRightPx = ((bmpW - chronoRect.right) * invScale).roundToInt().coerceAtLeast(0),
            chronoPadBottomPx = ((bmpH - chronoRect.bottom) * invScale).roundToInt().coerceAtLeast(0),
            touchIsVertical = touchVertical,
        )
    }

    private fun renderPill(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        state: FocusTimerController.FocusState,
        progress: Float,
        phaseLabel: String,
        timeText: String,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
        outChronoRect: RectF,
    ): Float {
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
        val orbR = orbDiameter / 2f
        val cy = pillRect.centerY()

        // Left: Play/Pause Orbital Ring Button
        val leftCx = pillRect.left + slotPad + orbR
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = surface.surfaceVariant
        canvas.drawCircle(leftCx, cy, orbR - 1f * d, scratch.fillPaint)

        val arcRect = scratch.rectB.apply {
            set(leftCx - orbR + 2f * d, cy - orbR + 2f * d, leftCx + orbR - 2f * d, cy + orbR - 2f * d)
        }
        scratch.strokePaint.pathEffect = null
        scratch.strokePaint.strokeWidth = 2.4f * d
        scratch.strokePaint.color = ColorUtils.setAlphaComponent(accent, 65)
        canvas.drawArc(arcRect, -90f, 360f, false, scratch.strokePaint)
        scratch.strokePaint.color = accent
        canvas.drawArc(arcRect, -90f, 360f * progress, false, scratch.strokePaint)

        if (haloProgress < 1f) {
            val alpha = ((1f - haloProgress) * 185).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(canvas, leftCx, cy, orbR + haloProgress * 3.4f * d, accent, alpha, d, scratch = scratch)
        }

        drawPlayPauseGlyph(canvas, leftCx, cy, orbR * 0.42f, surface.primaryText, state.running, scratch)

        // Right: Reset / Cycle Preset mini orb
        val rightCx = pillRect.right - slotPad - orbR
        scratch.fillPaint.color = ColorUtils.setAlphaComponent(accent, if (surface.isDark) 42 else 28)
        canvas.drawCircle(rightCx, cy, orbR - 3f * d, scratch.fillPaint)
        drawResetOrNextGlyph(
            canvas,
            rightCx,
            cy,
            orbR * 0.36f,
            accent,
            isReset = state.running || state.remainingMs < state.totalMs - 1000L,
            d = d,
            scratch = scratch,
        )

        // Center area: phase subtitle on top + time readout
        val centerLeft = leftCx + orbR + 5f * d
        val centerRight = rightCx - orbR - 5f * d
        val centerMaxW = (centerRight - centerLeft).coerceAtLeast(28f * d)
        val centerX = (centerLeft + centerRight) / 2f

        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textAlign = Paint.Align.CENTER
        p.color = accent
        p.textSize = (pillH * 0.155f).coerceIn(7.5f * d, 9.5f * d)
        val labelFm = p.fontMetrics
        val labelText = if (state.completedSessions > 0 && !state.running) {
            "$phaseLabel • ${state.completedSessions}"
        } else {
            phaseLabel
        }
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(labelText, p, centerMaxW),
            centerX,
            pillRect.top + 6.5f * d - labelFm.ascent,
            p,
        )

        val timeTop = pillRect.top + 15f * d
        val timeBottom = pillRect.bottom - 5f * d
        outChronoRect.set(centerLeft, timeTop, centerRight, timeBottom)

        val timePx = (pillH * 0.33f).coerceIn(11f * d, 19f * d)
        if (!state.running) {
            p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
            p.textAlign = Paint.Align.CENTER
            p.color = surface.primaryText
            p.textSize = WidgetCanvasUtils.computeFitTextSize(timeText, p, centerMaxW, timePx, 10f * d)
            val tFm = p.fontMetrics
            canvas.drawText(
                timeText,
                centerX,
                outChronoRect.centerY() - (tFm.ascent + tFm.descent) / 2f,
                p,
            )
        }

        canvas.restore()
        return timePx / d
    }

    private fun renderCircle(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        state: FocusTimerController.FocusState,
        progress: Float,
        phaseLabel: String,
        timeText: String,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
        outChronoRect: RectF,
    ): Float {
        val pad = 7f * d
        val r = ((min(w, h) - pad * 2f) / 2f).coerceAtLeast(22f * d)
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
                ColorUtils.setAlphaComponent(accent, if (surface.isDark) 42 else 28),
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

        val ringInset = (r * 0.14f).coerceIn(4f * d, 9f * d)
        val ringStroke = (r * 0.10f).coerceIn(2.6f * d, 5f * d)
        val ringR = r - ringInset
        val arcRect = scratch.rectB.apply { set(cx - ringR, cy - ringR, cx + ringR, cy + ringR) }

        val trackPaint = scratch.strokePaint
        trackPaint.pathEffect = null
        trackPaint.strokeWidth = ringStroke
        trackPaint.strokeCap = Paint.Cap.ROUND
        trackPaint.color = surface.surfaceVariant
        canvas.drawArc(arcRect, -90f, 360f, false, trackPaint)

        trackPaint.color = accent
        canvas.drawArc(arcRect, -90f, 360f * progress, false, trackPaint)

        if (haloProgress < 1f) {
            val alpha = ((1f - haloProgress) * 185).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(canvas, cx, cy, r + haloProgress * 3.2f * d, accent, alpha, d, scratch = scratch)
        }

        val innerW = ringR * 1.46f
        val p = scratch.textPaint
        p.textAlign = Paint.Align.CENTER
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD

        if (r >= 28f * d) {
            p.color = accent
            p.textSize = (r * 0.18f).coerceIn(7.5f * d, 10.5f * d)
            val lFm = p.fontMetrics
            canvas.drawText(phaseLabel, cx, cy - ringR * 0.56f - (lFm.ascent + lFm.descent) / 2f, p)
        }

        val timePx = (r * 0.42f).coerceIn(11f * d, 24f * d)
        outChronoRect.set(cx - innerW / 2f, cy - r * 0.30f, cx + innerW / 2f, cy + r * 0.30f)

        if (!state.running) {
            p.color = surface.primaryText
            p.textSize = WidgetCanvasUtils.computeFitTextSize(timeText, p, innerW, timePx, 9f * d)
            val tFm = p.fontMetrics
            canvas.drawText(timeText, cx, cy - (tFm.ascent + tFm.descent) / 2f, p)
        }

        if (r >= 26f * d) {
            drawPlayPauseGlyph(canvas, cx, cy + ringR * 0.58f, (r * 0.14f).coerceIn(3.5f * d, 7f * d), accent, state.running, scratch)
        }

        canvas.restore()
        return (timePx / d).coerceIn(11f, 26f)
    }

    private fun renderSquareCard(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        state: FocusTimerController.FocusState,
        progress: Float,
        phaseLabel: String,
        timeText: String,
        haloProgress: Float,
        pressScale: Float,
        surface: WidgetCanvasUtils.SurfaceColors,
        accent: Int,
        scratch: WidgetCanvasUtils.RenderScratch,
        outChronoRect: RectF,
    ): Float {
        val pad = 7f * d
        val cardRect = scratch.rectA.apply { set(pad, pad, w - pad, h - pad) }
        val cw = cardRect.width()
        val ch = cardRect.height()

        canvas.save()
        canvas.scale(pressScale, pressScale, cardRect.centerX(), cardRect.centerY())

        WidgetCanvasUtils.drawRoundedSurface(canvas, cardRect, min(cw, ch) * 0.16f, surface, d, scratch)

        val innerPad = (min(cw, ch) * 0.09f).coerceIn(9f * d, 14f * d)
        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textSize = (ch * 0.082f).coerceIn(10f * d, 13f * d)
        p.color = accent
        p.textAlign = Paint.Align.LEFT
        val hFm = p.fontMetrics
        canvas.drawText(phaseLabel, cardRect.left + innerPad, cardRect.top + innerPad - hFm.ascent, p)

        if (state.completedSessions > 0) {
            p.textAlign = Paint.Align.RIGHT
            p.color = surface.secondaryText
            canvas.drawText("${state.completedSessions} done", cardRect.right - innerPad, cardRect.top + innerPad - hFm.ascent, p)
        }

        val btnH = (ch * 0.22f).coerceIn(26f * d, 36f * d)
        val btnY = cardRect.bottom - innerPad - btnH
        val playW = (cw - innerPad * 2f - 6f * d) * 0.64f
        val playRect = RectF(cardRect.left + innerPad, btnY, cardRect.left + innerPad + playW, btnY + btnH)
        val resetRect = RectF(playRect.right + 6f * d, btnY, cardRect.right - innerPad, btnY + btnH)

        // Hero Timer Arc & Time Readout
        val heroTop = cardRect.top + innerPad + (hFm.descent - hFm.ascent) + 4f * d
        val heroBottom = btnY - 6f * d
        val heroH = (heroBottom - heroTop).coerceAtLeast(36f * d)
        val arcBarRect = scratch.rectB.apply {
            set(cardRect.left + innerPad, heroTop, cardRect.right - innerPad, heroTop + 5f * d)
        }
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = surface.surfaceVariant
        canvas.drawRoundRect(arcBarRect, 2.5f * d, 2.5f * d, scratch.fillPaint)
        arcBarRect.right = arcBarRect.left + (cardRect.right - innerPad - arcBarRect.left) * progress
        scratch.fillPaint.color = accent
        canvas.drawRoundRect(arcBarRect, 2.5f * d, 2.5f * d, scratch.fillPaint)

        outChronoRect.set(cardRect.left + innerPad, heroTop + 7f * d, cardRect.right - innerPad, heroBottom)
        val timePx = (heroH * 0.48f).coerceIn(18f * d, 34f * d)

        if (!state.running) {
            p.textAlign = Paint.Align.CENTER
            p.color = surface.primaryText
            p.textSize = WidgetCanvasUtils.computeFitTextSize(timeText, p, outChronoRect.width(), timePx, 14f * d)
            val tFm = p.fontMetrics
            canvas.drawText(
                timeText,
                outChronoRect.centerX(),
                outChronoRect.centerY() - (tFm.ascent + tFm.descent) / 2f,
                p,
            )
        }

        // Bottom Buttons
        scratch.fillPaint.color = accent
        canvas.drawRoundRect(playRect, btnH / 2f, btnH / 2f, scratch.fillPaint)
        val glyphOnAccent = surface.palette?.onPrimary
            ?: if (surface.isDark) Color.rgb(20, 22, 26) else Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.color = glyphOnAccent
        p.textSize = (btnH * 0.36f).coerceIn(10f * d, 13f * d)
        val bFm = p.fontMetrics
        canvas.drawText(
            if (state.running) "Pause" else "Start",
            playRect.centerX(),
            playRect.centerY() - (bFm.ascent + bFm.descent) / 2f,
            p,
        )

        scratch.fillPaint.color = surface.surfaceVariant
        canvas.drawRoundRect(resetRect, btnH / 2f, btnH / 2f, scratch.fillPaint)
        p.color = surface.primaryText
        val secondaryLabel = if (state.running || state.remainingMs < state.totalMs - 1000L) "Reset" else "${state.presetMinutes}m"
        canvas.drawText(secondaryLabel, resetRect.centerX(), resetRect.centerY() - (bFm.ascent + bFm.descent) / 2f, p)

        if (haloProgress < 1f) {
            val alpha = ((1f - haloProgress) * 165).roundToInt().coerceIn(0, 255)
            WidgetCanvasUtils.drawDotHalo(
                canvas,
                cardRect.centerX(),
                cardRect.centerY(),
                min(cw, ch) * 0.48f + haloProgress * 4f * d,
                accent,
                alpha,
                d,
                scratch = scratch,
            )
        }

        canvas.restore()
        return (timePx / d).coerceIn(14f, 30f)
    }

    private fun drawPlayPauseGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        isRunning: Boolean,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val fill = scratch.fillPaint
        fill.shader = null
        fill.color = color
        if (isRunning) {
            val barW = r * 0.34f
            val barH = r * 1.15f
            val gap = r * 0.24f
            val left = RectF(cx - gap - barW, cy - barH / 2f, cx - gap, cy + barH / 2f)
            val right = RectF(cx + gap, cy - barH / 2f, cx + gap + barW, cy + barH / 2f)
            canvas.drawRoundRect(left, barW / 2f, barW / 2f, fill)
            canvas.drawRoundRect(right, barW / 2f, barW / 2f, fill)
        } else {
            val path = scratch.path
            path.reset()
            path.moveTo(cx - r * 0.38f, cy - r * 0.62f)
            path.lineTo(cx + r * 0.68f, cy)
            path.lineTo(cx - r * 0.38f, cy + r * 0.62f)
            path.close()
            canvas.drawPath(path, fill)
        }
    }

    private fun drawResetOrNextGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        isReset: Boolean,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        if (isReset) {
            val p = scratch.fillPaint
            p.shader = null
            p.color = color
            val sq = RectF(cx - r * 0.55f, cy - r * 0.55f, cx + r * 0.55f, cy + r * 0.55f)
            canvas.drawRoundRect(sq, 1.8f * d, 1.8f * d, p)
        } else {
            val s = scratch.strokePaint
            s.pathEffect = null
            s.strokeWidth = 1.7f * d
            s.color = color
            canvas.drawLine(cx - r * 0.62f, cy, cx + r * 0.62f, cy, s)
            canvas.drawLine(cx, cy - r * 0.62f, cx, cy + r * 0.62f, s)
        }
    }

    private fun resolveAccent(
        state: FocusTimerController.FocusState,
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
    ): Int {
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (isDark) Color.rgb(242, 243, 246) else Color.rgb(24, 25, 29)
        }
        if (palette != null) {
            return if (state.isBreakPhase) palette.secondary else palette.primary
        }
        return if (state.isBreakPhase) Color.rgb(46, 158, 91) else Color.rgb(215, 25, 33)
    }
}
