package com.abdulw2840.customwidgets.widgets.toggles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.abdulw2840.customwidgets.R
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import com.abdulw2840.customwidgets.root.RootRingerManager
import com.abdulw2840.customwidgets.widgets.WidgetCanvasUtils
import com.abdulw2840.customwidgets.widgets.WidgetSizeUtils
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders the 3-slot Quick Toggles widget (Torch | Auto-Rotate | Caffeine) as a sleek 2x1 Pill
 * or adaptive 2x2 labeled card across Color, Monochrome, and Material You styles.
 */
object QuickTogglesRenderer {

    data class RenderedToggles(
        val bitmap: Bitmap,
        val isSquareCard: Boolean,
        val padLeftPx: Int,
        val padTopPx: Int,
        val padRightPx: Int,
        val padBottomPx: Int,
    )

    fun render(
        context: Context,
        themeStyle: WidgetThemeStyle,
        state: QuickTogglesController.ToggleState,
        boxWidthDp: Float,
        boxHeightDp: Float,
        animSlot: Int = -1,
        animProgress: Float = 1f,
        slotScale: Float = 1f,
        maxDimPx: Int = 960,
    ): RenderedToggles {
        val isSquare = boxHeightDp >= 96f
        val bounds = WidgetSizeUtils.computeCanvasBounds(
            context = context,
            boxWidthDp = boxWidthDp,
            boxHeightDp = boxHeightDp,
            minWidthDp = 110f,
            minHeightDp = if (isSquare) 96f else 44f,
            maxDimPx = maxDimPx,
        )
        val bmpW = bounds.widthPx
        val bmpH = bounds.heightPx
        val d = bounds.density

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scratch = WidgetCanvasUtils.scratch()
        val surface = WidgetCanvasUtils.resolveSurfaceColors(context, themeStyle)
        val isRootActive = WidgetPrefs.wasRootKnownGranted(context) ||
            RootRingerManager.get(context).getCachedRootState() == true

        val touchRect: RectF
        if (isSquare) {
            touchRect = renderSquareCard(
                context = context,
                canvas = canvas,
                w = bmpW.toFloat(),
                h = bmpH.toFloat(),
                d = d,
                state = state,
                isRootActive = isRootActive,
                themeStyle = themeStyle,
                surface = surface,
                animSlot = animSlot,
                animProgress = animProgress,
                slotScale = slotScale,
                scratch = scratch,
            )
        } else {
            touchRect = renderPill(
                canvas = canvas,
                w = bmpW.toFloat(),
                h = bmpH.toFloat(),
                d = d,
                state = state,
                themeStyle = themeStyle,
                surface = surface,
                animSlot = animSlot,
                animProgress = animProgress,
                slotScale = slotScale,
                scratch = scratch,
            )
        }

        val invScale = 1f / bounds.scaleDown
        return RenderedToggles(
            bitmap = bitmap,
            isSquareCard = isSquare,
            padLeftPx = (touchRect.left * invScale).roundToInt().coerceAtLeast(0),
            padTopPx = (touchRect.top * invScale).roundToInt().coerceAtLeast(0),
            padRightPx = ((bmpW - touchRect.right) * invScale).roundToInt().coerceAtLeast(0),
            padBottomPx = ((bmpH - touchRect.bottom) * invScale).roundToInt().coerceAtLeast(0),
        )
    }

    private fun renderPill(
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        state: QuickTogglesController.ToggleState,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        animSlot: Int,
        animProgress: Float,
        slotScale: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ): RectF {
        val pillRect = WidgetCanvasUtils.computePillRect(
            w = w,
            h = h,
            d = d,
            padH = 3f * d,
            maxPillHDp = 58f,
            maxWidthRatio = 3.22f,
            minWidthRatio = 2.55f,
            outRect = scratch.rectA,
        )
        val pillH = pillRect.height()

        WidgetCanvasUtils.drawRoundedSurface(canvas, pillRect, pillH / 2f, surface, d, scratch)

        val slotPadding = 4.5f * d
        val circleDiameter = (pillH - slotPadding * 2f).coerceAtLeast(16f * d)
        val circleRadius = circleDiameter / 2f
        val centersStart = pillRect.left + slotPadding + circleRadius
        val centersEnd = pillRect.right - slotPadding - circleRadius
        val step = (centersEnd - centersStart) / 2f
        val cy = pillRect.centerY()

        val states = booleanArrayOf(state.torchOn, state.autoRotateOn, state.caffeineOn)
        val inactiveIconColor = when {
            surface.palette != null -> ColorUtils.setAlphaComponent(surface.palette.onSurfaceVariant, 210)
            surface.isDark -> Color.argb(175, 204, 208, 216)
            else -> Color.argb(170, 74, 80, 90)
        }

        for (i in 0..2) {
            val cx = centersStart + step * i
            val isOn = states[i]
            val scale = if (i == animSlot && animProgress < 1f) slotScale else 1f
            val r = (circleRadius - 1f * d) * scale
            val accent = slotAccent(i, themeStyle, surface)

            scratch.fillPaint.shader = null
            scratch.fillPaint.color = if (isOn) accent else surface.surfaceVariant
            canvas.drawCircle(cx, cy, r, scratch.fillPaint)

            scratch.strokePaint.pathEffect = null
            scratch.strokePaint.strokeWidth = if (isOn) 1.8f * d else 1f * d
            scratch.strokePaint.color = if (isOn) {
                accent
            } else {
                ColorUtils.setAlphaComponent(surface.outline, 130)
            }
            canvas.drawCircle(cx, cy, r, scratch.strokePaint)

            if (i == animSlot && animProgress < 1f) {
                val alpha = ((1f - animProgress) * 190).roundToInt().coerceIn(0, 255)
                WidgetCanvasUtils.drawDotHalo(canvas, cx, cy, r + animProgress * 3.8f * d, accent, alpha, d, scratch = scratch)
            }

            val glyphColor = if (isOn) activeGlyphColor(themeStyle, surface) else inactiveIconColor
            drawSlotGlyph(canvas, i, cx, cy, circleRadius * 0.44f, glyphColor, isOn, d, scratch)
        }

        return RectF(pillRect)
    }

    private fun renderSquareCard(
        context: Context,
        canvas: Canvas,
        w: Float,
        h: Float,
        d: Float,
        state: QuickTogglesController.ToggleState,
        isRootActive: Boolean,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
        animSlot: Int,
        animProgress: Float,
        slotScale: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ): RectF {
        val pad = 7f * d
        val cardRect = RectF(pad, pad, w - pad, h - pad)
        val cw = cardRect.width()
        val ch = cardRect.height()

        WidgetCanvasUtils.drawRoundedSurface(canvas, cardRect, min(cw, ch) * 0.16f, surface, d, scratch)

        val innerPad = (min(cw, ch) * 0.088f).coerceIn(8f * d, 14f * d)
        val p = scratch.textPaint
        p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
        p.textSize = (ch * 0.080f).coerceIn(10f * d, 13f * d)
        p.color = surface.secondaryText
        p.textAlign = Paint.Align.LEFT
        val hFm = p.fontMetrics
        canvas.drawText(
            WidgetCanvasUtils.fitTextWithEllipsis(
                context.getString(R.string.toggles_widget_label),
                p,
                (cw - innerPad * 2f - 20f * d).coerceAtLeast(40f * d),
            ),
            cardRect.left + innerPad,
            cardRect.top + innerPad - hFm.ascent,
            p,
        )

        if (isRootActive) {
            WidgetCanvasUtils.drawRootHashBadge(
                canvas,
                cardRect.right - innerPad - 7f * d,
                cardRect.top + innerPad + (hFm.descent - hFm.ascent) / 2f,
                7f * d,
                slotAccent(0, themeStyle, surface),
                surface.isDark,
                surface.palette,
                d,
                scratch,
            )
        }

        val rowsTop = cardRect.top + innerPad + (hFm.descent - hFm.ascent) + 7f * d
        val rowsBottom = cardRect.bottom - innerPad
        val rowGap = 5f * d
        val rowH = ((rowsBottom - rowsTop - rowGap * 2f) / 3f).coerceAtLeast(18f * d)

        val states = booleanArrayOf(state.torchOn, state.autoRotateOn, state.caffeineOn)
        val labels = arrayOf(
            if (state.torchOn) "Flashlight • On" else "Flashlight • Off",
            if (state.autoRotateOn) "Auto-Rotate • On" else "Rotate • Locked",
            if (state.caffeineOn) "Caffeine • 30m" else "Caffeine • Off",
        )

        for (i in 0..2) {
            val top = rowsTop + (rowH + rowGap) * i
            val rowRect = RectF(cardRect.left + innerPad, top, cardRect.right - innerPad, top + rowH)
            val scale = if (i == animSlot && animProgress < 1f) slotScale else 1f
            val isOn = states[i]
            val accent = slotAccent(i, themeStyle, surface)

            canvas.save()
            canvas.scale(scale, scale, rowRect.centerX(), rowRect.centerY())

            scratch.fillPaint.shader = null
            scratch.fillPaint.color = if (isOn) accent else surface.surfaceVariant
            canvas.drawRoundRect(rowRect, rowH / 2f, rowH / 2f, scratch.fillPaint)

            val iconCx = rowRect.left + rowH * 0.52f
            val glyphColor = if (isOn) activeGlyphColor(themeStyle, surface) else surface.primaryText
            drawSlotGlyph(canvas, i, iconCx, rowRect.centerY(), rowH * 0.25f, glyphColor, isOn, d, scratch)

            p.typeface = WidgetCanvasUtils.SANS_MEDIUM_BOLD
            p.textAlign = Paint.Align.LEFT
            p.color = if (isOn) activeGlyphColor(themeStyle, surface) else surface.primaryText
            val textX = rowRect.left + rowH * 0.92f
            val maxW = (rowRect.right - 10f * d - textX).coerceAtLeast(24f * d)
            p.textSize = WidgetCanvasUtils.computeFitTextSize(labels[i], p, maxW, rowH * 0.36f, 8.5f * d)
            val lFm = p.fontMetrics
            canvas.drawText(
                WidgetCanvasUtils.fitTextWithEllipsis(labels[i], p, maxW),
                textX,
                rowRect.centerY() - (lFm.ascent + lFm.descent) / 2f,
                p,
            )

            canvas.restore()
        }

        return RectF(cardRect.left + innerPad, rowsTop, cardRect.right - innerPad, rowsBottom)
    }

    private fun drawSlotGlyph(
        canvas: Canvas,
        slot: Int,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        isOn: Boolean,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        when (slot) {
            QuickTogglesController.SLOT_TORCH -> drawTorchGlyph(canvas, cx, cy, r, color, isOn, d, scratch)
            QuickTogglesController.SLOT_ROTATE -> drawRotateGlyph(canvas, cx, cy, r, color, d, scratch)
            else -> drawCaffeineGlyph(canvas, cx, cy, r, color, isOn, d, scratch)
        }
    }

    private fun drawTorchGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        isOn: Boolean,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val fill = scratch.fillPaint
        val path = scratch.path
        fill.shader = null
        fill.color = color
        // Stylised flashlight barrel & flare head
        path.reset()
        path.moveTo(cx - r * 0.56f, cy - r * 0.55f)
        path.lineTo(cx + r * 0.56f, cy - r * 0.55f)
        path.lineTo(cx + r * 0.30f, cy - r * 0.05f)
        path.lineTo(cx + r * 0.30f, cy + r * 0.78f)
        path.lineTo(cx - r * 0.30f, cy + r * 0.78f)
        path.lineTo(cx - r * 0.30f, cy - r * 0.05f)
        path.close()
        canvas.drawPath(path, fill)

        if (isOn) {
            val s = scratch.strokePaint
            s.pathEffect = null
            s.strokeWidth = 1.4f * d
            s.color = color
            canvas.drawLine(cx, cy - r * 0.75f, cx, cy - r * 1.05f, s)
            canvas.drawLine(cx - r * 0.50f, cy - r * 0.75f, cx - r * 0.72f, cy - r * 0.98f, s)
            canvas.drawLine(cx + r * 0.50f, cy - r * 0.75f, cx + r * 0.72f, cy - r * 0.98f, s)
        }
    }

    private fun drawRotateGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val stroke = scratch.strokePaint
        stroke.pathEffect = null
        stroke.strokeWidth = 1.85f * d
        stroke.color = color
        val arc = scratch.rectB.apply { set(cx - r * 0.78f, cy - r * 0.78f, cx + r * 0.78f, cy + r * 0.78f) }
        canvas.drawArc(arc, -40f, 265f, false, stroke)

        val angle = Math.toRadians(-40.0)
        val ax = cx + r * 0.78f * cos(angle).toFloat()
        val ay = cy + r * 0.78f * sin(angle).toFloat()
        val path = scratch.path
        path.reset()
        path.moveTo(ax + r * 0.25f, ay + r * 0.12f)
        path.lineTo(ax - r * 0.22f, ay + r * 0.28f)
        path.lineTo(ax + r * 0.08f, ay - r * 0.26f)
        path.close()
        scratch.fillPaint.shader = null
        scratch.fillPaint.color = color
        canvas.drawPath(path, scratch.fillPaint)
    }

    private fun drawCaffeineGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        isOn: Boolean,
        d: Float,
        scratch: WidgetCanvasUtils.RenderScratch,
    ) {
        val fill = scratch.fillPaint
        val stroke = scratch.strokePaint
        fill.shader = null
        fill.color = color
        // Minimal coffee cup body + handle + steam
        val cup = scratch.rectB.apply {
            set(cx - r * 0.62f, cy - r * 0.22f, cx + r * 0.38f, cy + r * 0.72f)
        }
        canvas.drawRoundRect(cup, r * 0.22f, r * 0.22f, fill)

        stroke.pathEffect = null
        stroke.strokeWidth = 1.6f * d
        stroke.color = color
        val handle = scratch.rectC.apply {
            set(cx + r * 0.22f, cy - r * 0.08f, cx + r * 0.74f, cy + r * 0.44f)
        }
        canvas.drawArc(handle, -90f, 180f, false, stroke)

        if (isOn) {
            stroke.strokeWidth = 1.3f * d
            canvas.drawLine(cx - r * 0.30f, cy - r * 0.44f, cx - r * 0.22f, cy - r * 0.80f, stroke)
            canvas.drawLine(cx + r * 0.06f, cy - r * 0.44f, cx + r * 0.14f, cy - r * 0.80f, stroke)
        }
    }

    private fun slotAccent(
        slot: Int,
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
    ): Int {
        if (themeStyle == WidgetThemeStyle.MONOCHROME) {
            return if (surface.isDark) Color.rgb(242, 243, 246) else Color.rgb(24, 25, 29)
        }
        surface.palette?.let { p ->
            return when (slot) {
                QuickTogglesController.SLOT_TORCH -> p.tertiary
                QuickTogglesController.SLOT_ROTATE -> p.secondary
                else -> p.primary
            }
        }
        return when (slot) {
            QuickTogglesController.SLOT_TORCH -> Color.rgb(242, 166, 36)
            QuickTogglesController.SLOT_ROTATE -> Color.rgb(46, 146, 232)
            else -> Color.rgb(46, 158, 91)
        }
    }

    private fun activeGlyphColor(
        themeStyle: WidgetThemeStyle,
        surface: WidgetCanvasUtils.SurfaceColors,
    ): Int = when {
        surface.palette != null -> surface.palette.onPrimary
        themeStyle == WidgetThemeStyle.MONOCHROME && surface.isDark -> Color.rgb(20, 22, 26)
        else -> Color.WHITE
    }
}
