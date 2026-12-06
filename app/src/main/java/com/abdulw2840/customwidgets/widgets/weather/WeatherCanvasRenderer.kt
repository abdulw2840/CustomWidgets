package com.abdulw2840.customwidgets.widgets.weather

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import com.abdulw2840.customwidgets.widgets.WidgetMaterialYouPalette
import com.abdulw2840.customwidgets.widgets.WidgetThemeStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared dynamic Canvas weather icon renderer matching Lawnchair experimental's
 * WeatherCanvasRenderer across Color, Monochrome, and Material You styles.
 */
object WeatherCanvasRenderer {

    fun drawWeatherGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        wmoCode: Int,
        isDay: Boolean,
        themeStyle: WidgetThemeStyle,
        isDark: Boolean,
        palette: WidgetMaterialYouPalette?,
        density: Float,
        iconFillPaint: Paint,
        iconStrokePaint: Paint,
        arcRect: RectF,
        shapePath: Path,
        forceLightOnDarkBg: Boolean = false,
    ) {
        val monoInk = when {
            forceLightOnDarkBg -> Color.rgb(244, 246, 250)
            themeStyle == WidgetThemeStyle.MATERIAL_YOU && palette != null -> palette.primary
            isDark -> Color.rgb(240, 242, 246)
            else -> Color.rgb(26, 28, 34)
        }
        val sunColor = when (themeStyle) {
            WidgetThemeStyle.MONOCHROME -> monoInk
            WidgetThemeStyle.MATERIAL_YOU -> Color.rgb(255, 193, 48).let { warm ->
                if (palette != null && !isDark) ColorUtils.blendARGB(warm, palette.tertiary, 0.25f) else warm
            }
            WidgetThemeStyle.COLOR -> Color.rgb(255, 186, 26)
        }
        val moonColor = when (themeStyle) {
            WidgetThemeStyle.MONOCHROME -> monoInk
            WidgetThemeStyle.MATERIAL_YOU -> Color.rgb(255, 213, 79).let { lunar ->
                if (palette != null && !isDark) ColorUtils.blendARGB(lunar, palette.primary, 0.35f) else lunar
            }
            WidgetThemeStyle.COLOR -> Color.rgb(255, 213, 79)
        }
        val cloudColor = when (themeStyle) {
            WidgetThemeStyle.MONOCHROME ->
                ColorUtils.setAlphaComponent(monoInk, if (isDark || forceLightOnDarkBg) 232 else 220)
            WidgetThemeStyle.MATERIAL_YOU -> when {
                palette == null -> if (isDark) Color.rgb(220, 226, 238) else Color.rgb(112, 126, 148)
                isDark -> ColorUtils.blendARGB(palette.onSurface, palette.primary, 0.25f)
                else -> ColorUtils.blendARGB(palette.onSurfaceVariant, palette.primary, 0.3f)
            }
            WidgetThemeStyle.COLOR -> when {
                forceLightOnDarkBg -> Color.rgb(232, 238, 248)
                isDark -> Color.rgb(222, 228, 238)
                else -> Color.rgb(116, 128, 148)
            }
        }
        val rainColor = when (themeStyle) {
            WidgetThemeStyle.MONOCHROME -> monoInk
            WidgetThemeStyle.MATERIAL_YOU -> palette?.primary ?: Color.rgb(79, 172, 254)
            WidgetThemeStyle.COLOR ->
                if (forceLightOnDarkBg) Color.rgb(125, 203, 255) else Color.rgb(66, 165, 245)
        }
        val snowColor = when (themeStyle) {
            WidgetThemeStyle.MONOCHROME -> monoInk
            WidgetThemeStyle.MATERIAL_YOU -> palette?.secondary ?: Color.rgb(165, 235, 248)
            WidgetThemeStyle.COLOR -> Color.rgb(168, 235, 248)
        }
        val boltColor =
            if (themeStyle == WidgetThemeStyle.MONOCHROME) monoInk else Color.rgb(255, 213, 79)

        when (wmoCode) {
            0 -> {
                if (isDay) {
                    drawSun(canvas, cx, cy, r * 0.92f, sunColor, density, iconFillPaint, iconStrokePaint)
                } else {
                    drawMoon(canvas, cx, cy, r * 0.92f, moonColor, iconFillPaint, shapePath)
                }
            }

            1, 2 -> {
                if (isDay) {
                    drawSun(canvas, cx - r * 0.28f, cy - r * 0.28f, r * 0.56f, sunColor, density, iconFillPaint, iconStrokePaint)
                    drawCloud(canvas, cx + r * 0.14f, cy + r * 0.24f, r * 0.78f, cloudColor, iconFillPaint, arcRect)
                } else {
                    drawMoon(canvas, cx + r * 0.28f, cy - r * 0.26f, r * 0.58f, moonColor, iconFillPaint, shapePath)
                    drawCloud(canvas, cx - r * 0.10f, cy + r * 0.24f, r * 0.78f, cloudColor, iconFillPaint, arcRect)
                }
            }

            3, 45, 48 -> {
                drawCloud(canvas, cx, cy + r * 0.08f, r * 0.95f, cloudColor, iconFillPaint, arcRect)
            }

            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> {
                drawCloud(canvas, cx, cy - r * 0.14f, r * 0.88f, cloudColor, iconFillPaint, arcRect)
                iconStrokePaint.color = rainColor
                iconStrokePaint.strokeWidth = (r * 0.14f).coerceIn(1.5f * density, 2.8f * density)
                for (i in -1..1) {
                    val dx = cx + i * r * 0.42f
                    val dy = cy + r * 0.36f
                    canvas.drawLine(dx, dy, dx - r * 0.14f, dy + r * 0.38f, iconStrokePaint)
                }
            }

            71, 73, 75, 77, 85, 86 -> {
                drawCloud(canvas, cx, cy - r * 0.14f, r * 0.88f, cloudColor, iconFillPaint, arcRect)
                iconFillPaint.color = snowColor
                for (i in -1..1) {
                    val sx = cx + i * r * 0.42f
                    val sy = cy + r * 0.52f
                    canvas.drawCircle(sx, sy, (r * 0.11f).coerceAtLeast(1.4f * density), iconFillPaint)
                }
            }

            95, 96, 99 -> {
                drawCloud(canvas, cx, cy - r * 0.16f, r * 0.88f, cloudColor, iconFillPaint, arcRect)
                iconFillPaint.color = boltColor
                shapePath.reset()
                shapePath.moveTo(cx + r * 0.06f, cy + r * 0.12f)
                shapePath.lineTo(cx - r * 0.20f, cy + r * 0.52f)
                shapePath.lineTo(cx + r * 0.02f, cy + r * 0.52f)
                shapePath.lineTo(cx - r * 0.12f, cy + r * 0.92f)
                shapePath.lineTo(cx + r * 0.24f, cy + r * 0.42f)
                shapePath.lineTo(cx + r * 0.02f, cy + r * 0.42f)
                shapePath.close()
                canvas.drawPath(shapePath, iconFillPaint)
            }

            else -> {
                if (isDay) {
                    drawSun(canvas, cx, cy, r * 0.92f, sunColor, density, iconFillPaint, iconStrokePaint)
                } else {
                    drawMoon(canvas, cx, cy, r * 0.92f, moonColor, iconFillPaint, shapePath)
                }
            }
        }
    }

    private fun drawSun(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        density: Float,
        iconFillPaint: Paint,
        iconStrokePaint: Paint,
    ) {
        iconFillPaint.color = color
        canvas.drawCircle(cx, cy, r * 0.46f, iconFillPaint)

        iconStrokePaint.color = color
        iconStrokePaint.strokeWidth = (r * 0.12f).coerceIn(1.5f * density, 2.8f * density)
        for (i in 0 until 8) {
            val angle = i * (PI / 4.0)
            val x1 = cx + (r * 0.66f * cos(angle)).toFloat()
            val y1 = cy + (r * 0.66f * sin(angle)).toFloat()
            val x2 = cx + (r * 0.92f * cos(angle)).toFloat()
            val y2 = cy + (r * 0.92f * sin(angle)).toFloat()
            canvas.drawLine(x1, y1, x2, y2, iconStrokePaint)
        }
    }

    private fun drawMoon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        iconFillPaint: Paint,
        shapePath: Path,
    ) {
        val s = r / 9f
        fun px(vx: Float) = cx + (vx - 12f) * s
        fun py(vy: Float) = cy + (vy - 12f) * s

        shapePath.reset()
        shapePath.moveTo(px(12f), py(3f))
        shapePath.cubicTo(px(7.03f), py(3f), px(3f), py(7.03f), px(3f), py(12f))
        shapePath.cubicTo(px(3f), py(16.97f), px(7.03f), py(21f), px(12f), py(21f))
        shapePath.cubicTo(px(16.97f), py(21f), px(21f), py(16.97f), px(21f), py(12f))
        shapePath.cubicTo(px(21f), py(11.54f), px(20.96f), py(11.08f), px(20.9f), py(10.64f))
        shapePath.cubicTo(px(19.92f), py(12.01f), px(18.32f), py(12.9f), px(16.5f), py(12.9f))
        shapePath.cubicTo(px(13.52f), py(12.9f), px(11.1f), py(10.48f), px(11.1f), py(7.5f))
        shapePath.cubicTo(px(11.1f), py(5.69f), px(11.99f), py(4.08f), px(13.36f), py(3.1f))
        shapePath.cubicTo(px(12.92f), py(3.04f), px(12.46f), py(3f), px(12f), py(3f))
        shapePath.close()

        iconFillPaint.color = color
        canvas.drawPath(shapePath, iconFillPaint)
    }

    private fun drawCloud(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        iconFillPaint: Paint,
        arcRect: RectF,
    ) {
        iconFillPaint.color = color
        val baseTop = cy - r * 0.05f
        val baseBottom = cy + r * 0.42f
        arcRect.set(cx - r * 0.78f, baseTop, cx + r * 0.78f, baseBottom)
        canvas.drawRoundRect(arcRect, r * 0.24f, r * 0.24f, iconFillPaint)
        canvas.drawCircle(cx - r * 0.22f, cy - r * 0.08f, r * 0.36f, iconFillPaint)
        canvas.drawCircle(cx + r * 0.24f, cy - r * 0.02f, r * 0.28f, iconFillPaint)
    }
}
