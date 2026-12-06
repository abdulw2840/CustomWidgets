package com.abdulw2840.customwidgets.widgets.ringer

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.abdulw2840.customwidgets.prefs.WidgetPrefs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Renders the Nothing OS-style 3-segment Ringer Mode pill widget onto an ARGB_8888 Bitmap
 * using the exact Canvas geometry, palette, strokes, and custom vector glyph paths from
 * Lawnchair-Root's RingerModePillView.
 */
object RingerModePillRenderer {

    data class RenderedPill(
        val bitmap: Bitmap,
        val boxWidthPx: Int,
        val boxHeightPx: Int,
        val pillLeftPx: Int,
        val pillTopPx: Int,
        val pillRightPadPx: Int,
        val pillBottomPadPx: Int,
    )

    fun render(
        context: Context,
        activeIndex: Int,
        boxWidthDp: Float,
        boxHeightDp: Float,
    ): RenderedPill {
        val density = context.resources.displayMetrics.density.coerceIn(1f, 4f)
        val safeW = (boxWidthDp.coerceAtLeast(110f) * density).roundToInt()
        val safeH = (boxHeightDp.coerceAtLeast(44f) * density).roundToInt()

        // Cap bitmap scale cleanly so Binder RemoteViews transfers remain fast and under limits.
        val maxDimPx = 1200
        val scaleDown = min(1f, min(maxDimPx.toFloat() / safeW, maxDimPx.toFloat() / safeH))
        val bmpW = (safeW * scaleDown).roundToInt().coerceAtLeast(64)
        val bmpH = (safeH * scaleDown).roundToInt().coerceAtLeast(32)
        val d = density * scaleDown

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val w = bmpW.toFloat()
        val h = bmpH.toFloat()
        val padH = 3f * d
        val maxPillHeight = min(h - 4f * d, 58f * d)
        val maxPillWidth = (w - padH * 2f).coerceAtLeast(32f * d)
        val pillHeight = min(maxPillHeight, maxPillWidth / 2.65f).coerceAtLeast(30f * d)
        val pillWidth = min(maxPillWidth, pillHeight * 3.22f).coerceAtLeast(pillHeight * 2.55f)
        val left = (w - pillWidth) / 2f
        val top = (h - pillHeight) / 2f

        val pillRect = RectF(left, top, left + pillWidth, top + pillHeight)
        val glyphBounds = RectF()
        val bellPath = Path()

        val isDark = when (WidgetPrefs.getRingerTheme(context)) {
            WidgetPrefs.THEME_LIGHT -> false
            WidgetPrefs.THEME_DARK -> true
            else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }

        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDark) Color.rgb(24, 25, 29) else Color.rgb(244, 245, 247)
        }
        val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = if (isDark) Color.argb(46, 255, 255, 255) else Color.argb(30, 0, 0, 0)
        }

        val cornerRadius = pillHeight / 2f
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillBgPaint)
        canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, pillStrokePaint)

        val slotPadding = 4.5f * d
        val circleDiameter = (pillHeight - slotPadding * 2f).coerceAtLeast(16f * d)
        val circleRadius = circleDiameter / 2f
        val centersStart = pillRect.left + slotPadding + circleRadius
        val centersEnd = pillRect.right - slotPadding - circleRadius
        val step = (centersEnd - centersStart) / 2f

        val slotFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isDark) Color.rgb(34, 36, 41) else Color.rgb(233, 235, 239)
        }
        val slotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = if (isDark) Color.argb(36, 255, 255, 255) else Color.argb(24, 0, 0, 0)
        }

        for (i in 0..2) {
            val cx = centersStart + step * i
            canvas.drawCircle(cx, pillRect.centerY(), circleRadius - 1f * d, slotFillPaint)
            canvas.drawCircle(cx, pillRect.centerY(), circleRadius - 1f * d, slotRingPaint)
        }

        val clampedIndex = activeIndex.coerceIn(0, 2)
        val thumbCx = centersStart + step * clampedIndex
        val puckRadius = circleRadius - 1f * d

        val thumbAccent = when (clampedIndex) {
            RingerModeController.INDEX_SILENT -> Color.rgb(215, 25, 33)
            RingerModeController.INDEX_VIBRATE -> Color.rgb(79, 86, 102)
            else -> Color.rgb(46, 158, 91)
        }
        val puckFill = when (clampedIndex) {
            RingerModeController.INDEX_SILENT -> Color.rgb(215, 25, 33)
            RingerModeController.INDEX_VIBRATE ->
                if (isDark) Color.rgb(66, 70, 82) else Color.rgb(34, 37, 44)
            else -> Color.rgb(46, 158, 91)
        }

        val activePuckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = puckFill
        }
        val activeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * d
            color = thumbAccent
        }
        canvas.drawCircle(thumbCx, pillRect.centerY(), puckRadius, activePuckPaint)
        canvas.drawCircle(thumbCx, pillRect.centerY(), puckRadius, activeRingPaint)

        val inactiveColor = if (isDark) {
            Color.argb(175, 204, 208, 216)
        } else {
            Color.argb(170, 74, 80, 90)
        }
        val glyphRadius = circleRadius * 0.45f
        val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val iconStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (i in 0..2) {
            val cx = centersStart + step * i
            val cy = pillRect.centerY()
            val tint = if (i == clampedIndex) Color.WHITE else inactiveColor
            when (i) {
                RingerModeController.INDEX_SILENT ->
                    drawSilentIcon(canvas, cx, cy, glyphRadius, tint, d, iconFillPaint, iconStrokePaint, bellPath)
                RingerModeController.INDEX_VIBRATE ->
                    drawVibrateIcon(canvas, cx, cy, glyphRadius, tint, d, iconFillPaint, iconStrokePaint, glyphBounds)
                else ->
                    drawSoundIcon(canvas, cx, cy, glyphRadius, tint, d, iconFillPaint, iconStrokePaint, bellPath, glyphBounds)
            }
        }

        // Report unscaled widget padding around the pill so RemoteViews touch zones match 1:1.
        val invScale = 1f / scaleDown
        val leftPad = (pillRect.left * invScale).roundToInt().coerceAtLeast(0)
        val topPad = (pillRect.top * invScale).roundToInt().coerceAtLeast(0)
        val rightPad = ((bmpW - pillRect.right) * invScale).roundToInt().coerceAtLeast(0)
        val bottomPad = ((bmpH - pillRect.bottom) * invScale).roundToInt().coerceAtLeast(0)

        return RenderedPill(
            bitmap = bitmap,
            boxWidthPx = safeW,
            boxHeightPx = safeH,
            pillLeftPx = leftPad,
            pillTopPx = topPad,
            pillRightPadPx = rightPad,
            pillBottomPadPx = bottomPad,
        )
    }

    private fun drawSilentIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        d: Float,
        fillPaint: Paint,
        strokePaint: Paint,
        bellPath: Path,
    ) {
        drawBellSilhouette(canvas, cx, cy, r * 0.90f, color, d, fillPaint, bellPath)
        strokePaint.color = color
        strokePaint.strokeWidth = 2.0f * d
        val sx = cx - r * 0.78f
        val sy = cy - r * 0.78f
        canvas.drawLine(sx, sy, sx + r * 1.56f, sy + r * 1.56f, strokePaint)
    }

    private fun drawVibrateIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        d: Float,
        fillPaint: Paint,
        strokePaint: Paint,
        bounds: RectF,
    ) {
        val phoneW = r * 0.72f
        val phoneH = r * 1.24f
        bounds.set(cx - phoneW / 2f, cy - phoneH / 2f, cx + phoneW / 2f, cy + phoneH / 2f)
        strokePaint.color = color
        strokePaint.strokeWidth = 1.85f * d
        canvas.drawRoundRect(bounds, 2.2f * d, 2.2f * d, strokePaint)

        fillPaint.color = color
        canvas.drawCircle(cx, cy + phoneH * 0.3f, 0.9f * d, fillPaint)

        strokePaint.strokeWidth = 1.6f * d
        val leftX = cx - phoneW * 0.92f
        val rightX = cx + phoneW * 0.92f
        val waveH = phoneH * 0.34f
        canvas.drawLine(leftX, cy - waveH, leftX - 1.5f * d, cy, strokePaint)
        canvas.drawLine(leftX - 1.5f * d, cy, leftX, cy + waveH, strokePaint)
        canvas.drawLine(rightX, cy - waveH, rightX + 1.5f * d, cy, strokePaint)
        canvas.drawLine(rightX + 1.5f * d, cy, rightX, cy + waveH, strokePaint)
    }

    private fun drawSoundIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        d: Float,
        fillPaint: Paint,
        strokePaint: Paint,
        bellPath: Path,
        bounds: RectF,
    ) {
        drawBellSilhouette(canvas, cx - r * 0.1f, cy, r * 0.88f, color, d, fillPaint, bellPath)
        strokePaint.color = ColorUtils.setAlphaComponent(color, 255)
        strokePaint.strokeWidth = 1.65f * d

        val arcCenterX = cx + r * 0.32f
        val r1 = r * 0.42f
        val r2 = r * 0.74f
        bounds.set(arcCenterX - r1, cy - r1, arcCenterX + r1, cy + r1)
        canvas.drawArc(bounds, -42f, 84f, false, strokePaint)
        bounds.set(arcCenterX - r2, cy - r2, arcCenterX + r2, cy + r2)
        canvas.drawArc(bounds, -44f, 88f, false, strokePaint)
    }

    private fun drawBellSilhouette(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        d: Float,
        fillPaint: Paint,
        bellPath: Path,
    ) {
        fillPaint.color = color
        bellPath.reset()
        bellPath.moveTo(cx - r * 0.58f, cy + r * 0.42f)
        bellPath.lineTo(cx - r * 0.46f, cy + r * 0.18f)
        bellPath.quadTo(cx - r * 0.46f, cy - r * 0.54f, cx, cy - r * 0.54f)
        bellPath.quadTo(cx + r * 0.46f, cy - r * 0.54f, cx + r * 0.46f, cy + r * 0.18f)
        bellPath.lineTo(cx + r * 0.58f, cy + r * 0.42f)
        bellPath.close()

        canvas.drawPath(bellPath, fillPaint)
        canvas.drawCircle(cx, cy - r * 0.66f, 1.3f * d, fillPaint)
        canvas.drawCircle(cx, cy + r * 0.62f, 1.7f * d, fillPaint)
    }
}
