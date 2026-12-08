package com.customwidgets.app.widgets.mclock

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.customwidgets.app.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * Configuration screen for Analog Clock (Material You), wrapped in an opaque
 * Material 3 floating card matching all other CustomWidgets config dialogs.
 */
class MClockConfigActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val p = mclockPrefs(this)
        val dp = resources.displayMetrics.density

        val outer = FrameLayout(this).apply {
            val outerPad = (20 * dp).toInt()
            setPadding(outerPad, outerPad, outerPad, outerPad)
        }
        val card = MaterialCardView(this).apply {
            radius = 28 * dp
            cardElevation = 6 * dp
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * dp).toInt()
            setPadding(pad, pad, pad, pad)
        }
        column.addView(
            TextView(this).apply {
                text = getString(R.string.mclk_config_title)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_HeadlineSmall)
            },
        )

        val preview = FrameLayout(this)
        val size = (176 * dp).toInt()
        column.addView(
            preview,
            LinearLayout.LayoutParams(size, size).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = (14 * dp).toInt()
                bottomMargin = (8 * dp).toInt()
            },
        )

        val switches = LinkedHashMap<String, MaterialSwitch>()
        fun refresh() {
            val face = mclockFace(applicationContext, 176f, 176f) { switches[it]?.isChecked == true }
            preview.removeAllViews()
            preview.addView(face.apply(applicationContext, preview))
        }

        MCLOCK_OPTIONS.forEach { (key, label) ->
            switches[key] = MaterialSwitch(this).apply {
                text = label
                minHeight = (48 * dp).toInt()
                isChecked = mclockOn(context, id, key)
                setOnCheckedChangeListener { _, _ -> refresh() }
                column.addView(this, LinearLayout.LayoutParams(-1, -2))
            }
        }
        refresh()

        column.addView(
            MaterialButton(this).apply {
                text = getString(R.string.save_and_apply)
                setOnClickListener {
                    p.edit().apply { switches.forEach { (k, s) -> putBoolean("$k$id", s.isChecked) } }.apply()
                    renderMClock(context, AppWidgetManager.getInstance(context), id)
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                }
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = (14 * dp).toInt() },
        )

        val scroll = ScrollView(this).apply { addView(column) }
        card.addView(
            scroll,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        outer.addView(
            card,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER),
        )
        setContentView(outer)
    }
}
