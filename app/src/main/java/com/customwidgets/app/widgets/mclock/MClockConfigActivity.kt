package com.customwidgets.app.widgets.mclock

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

class MClockConfigActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return finish()
        val p = mclockPrefs(this)
        val dp = resources.displayMetrics.density
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * dp).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val analog = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className ==
            AnalogMClockProvider::class.java.name
        val preview = FrameLayout(this)
        val size = (180 * dp).toInt()
        column.addView(preview, LinearLayout.LayoutParams(size, size).apply { gravity = Gravity.CENTER_HORIZONTAL })
        val switches = LinkedHashMap<String, MaterialSwitch>()
        // Live preview: the same RemoteViews the home screen gets
        fun refresh() {
            val face = mclockFace(applicationContext, analog, 180f, 180f) { switches[it]?.isChecked == true }
            preview.removeAllViews()
            preview.addView(face.apply(applicationContext, preview))
            preview.alpha = 0.3f
            preview.animate().alpha(1f).setDuration(250).start()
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
        column.addView(MaterialButton(this).apply {
            text = "Save"
            setOnClickListener {
                p.edit().apply { switches.forEach { (k, s) -> putBoolean("$k$id", s.isChecked) } }.apply()
                renderMClock(context, AppWidgetManager.getInstance(context), id)
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }
        })
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
