package com.customwidgets.app.widgets.designerclock

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.customwidgets.app.R
import com.customwidgets.app.prefs.WidgetPrefs
import com.customwidgets.app.widgets.WidgetRenderExecutor
import com.customwidgets.app.widgets.WidgetThemeStyle
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Unified Designer Clock Settings: Digital / Analog / World Clock modes,
 * Circular / Square shape, 10 Designer fonts with live preview, per-element
 * toggles (AM/PM, Day, Month, Seconds, City), multi-city World Clock selector,
 * and Background Opacity slider + Text Contrast.
 */
class DesignerClockConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var selectedFontId = 0
    private var selectedWorldCities = mutableListOf("LOCAL", "America/New_York", "Europe/London", "Asia/Tokyo")
    private var selectedCircleZone = "America/New_York"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        setContentView(R.layout.activity_designer_clock_config)

        selectedFontId = WidgetPrefs.getDesignerClockFont(this, appWidgetId)
        selectedWorldCities = WidgetPrefs.getDesignerClockWorldCities(this, appWidgetId).toMutableList()
        selectedCircleZone = WidgetPrefs.getDesignerClockCircleZone(this, appWidgetId)

        val previewCard = findViewById<MaterialCardView>(R.id.card_dc_live_preview)
        val tvPreviewTop = findViewById<TextView>(R.id.tv_dc_preview_meta_top)
        val tvPreviewTime = findViewById<TextView>(R.id.tv_dc_preview_time)
        val tvPreviewDate = findViewById<TextView>(R.id.tv_dc_preview_date)

        val rgMode = findViewById<RadioGroup>(R.id.rg_dc_mode)
        val rgShape = findViewById<RadioGroup>(R.id.rg_dc_shape)
        val variationSection = findViewById<LinearLayout>(R.id.layout_dc_variation)
        val rgVariation = findViewById<RadioGroup>(R.id.rg_dc_variation)
        val btnPickFont = findViewById<MaterialButton>(R.id.btn_dc_pick_font)
        val rgFormat = findViewById<RadioGroup>(R.id.rg_dc_time_format)

        val switchAmPm = findViewById<MaterialSwitch>(R.id.switch_dc_ampm)
        val switchDay = findViewById<MaterialSwitch>(R.id.switch_dc_day)
        val switchMonth = findViewById<MaterialSwitch>(R.id.switch_dc_month)
        val switchSeconds = findViewById<MaterialSwitch>(R.id.switch_dc_seconds)
        val switchCity = findViewById<MaterialSwitch>(R.id.switch_dc_city)

        val worldSection = findViewById<LinearLayout>(R.id.layout_dc_world_section)
        val btnWorldCities = findViewById<MaterialButton>(R.id.btn_dc_world_cities)
        val btnCircleCity = findViewById<MaterialButton>(R.id.btn_dc_circle_city)

        val rgTheme = findViewById<RadioGroup>(R.id.rg_dc_theme)
        val sliderPadding = findViewById<Slider>(R.id.slider_dc_padding)
        val tvPaddingDp = findViewById<TextView>(R.id.tv_dc_padding_dp)
        val pureM3Notice = findViewById<TextView>(R.id.tv_dc_pure_m3_notice)
        val opacitySection = findViewById<LinearLayout>(R.id.layout_dc_opacity_section)
        val sliderOpacity = findViewById<Slider>(R.id.slider_dc_opacity)
        val tvOpacityPct = findViewById<TextView>(R.id.tv_dc_opacity_pct)
        val rgContrast = findViewById<RadioGroup>(R.id.rg_dc_contrast)

        val isPureM3 = WidgetPrefs.resolveWidgetThemeStyle(this, appWidgetId) == WidgetThemeStyle.MATERIAL_YOU
        if (isPureM3) {
            pureM3Notice.visibility = View.VISIBLE
            opacitySection.visibility = View.GONE
        } else {
            pureM3Notice.visibility = View.GONE
            opacitySection.visibility = View.VISIBLE
        }

        // Restore initial state
        when (WidgetPrefs.getDesignerClockMode(this, appWidgetId)) {
            WidgetPrefs.DC_MODE_ANALOG -> rgMode.check(R.id.rb_dc_analog)
            WidgetPrefs.DC_MODE_WORLD -> rgMode.check(R.id.rb_dc_world)
            else -> rgMode.check(R.id.rb_dc_digital)
        }
        rgShape.check(
            if (WidgetPrefs.getDesignerClockShape(this, appWidgetId) == WidgetPrefs.SHAPE_CIRCLE) {
                R.id.rb_dc_circle
            } else {
                R.id.rb_dc_square
            },
        )
        when (WidgetPrefs.getDesignerClockLayoutStyle(this, appWidgetId)) {
            WidgetPrefs.DC_LAYOUT_STACKED -> rgVariation.check(R.id.rb_dc_var_stacked)
            WidgetPrefs.DC_LAYOUT_SPLIT -> rgVariation.check(R.id.rb_dc_var_split)
            else -> rgVariation.check(R.id.rb_dc_var_auto)
        }
        when (WidgetPrefs.getDesignerClockTimeFormat(this, appWidgetId)) {
            WidgetPrefs.DC_TIME_FORMAT_12H -> rgFormat.check(R.id.rb_dc_fmt_12h)
            WidgetPrefs.DC_TIME_FORMAT_24H -> rgFormat.check(R.id.rb_dc_fmt_24h)
            else -> rgFormat.check(R.id.rb_dc_fmt_auto)
        }
        switchAmPm.isChecked = WidgetPrefs.isDesignerClockShowAmPm(this, appWidgetId)
        switchDay.isChecked = WidgetPrefs.isDesignerClockShowDay(this, appWidgetId)
        switchMonth.isChecked = WidgetPrefs.isDesignerClockShowMonth(this, appWidgetId)
        switchSeconds.isChecked = WidgetPrefs.isDesignerClockShowSeconds(this, appWidgetId)
        switchCity.isChecked = WidgetPrefs.isDesignerClockShowCity(this, appWidgetId)

        when (WidgetPrefs.getRingerTheme(this)) {
            WidgetPrefs.THEME_LIGHT -> rgTheme.check(R.id.rb_dc_theme_light)
            WidgetPrefs.THEME_DARK -> rgTheme.check(R.id.rb_dc_theme_dark)
            else -> rgTheme.check(R.id.rb_dc_theme_auto)
        }

        val initialPadding = WidgetPrefs.getDesignerClockContentPaddingDp(this, appWidgetId)
        sliderPadding.value = initialPadding.toFloat()
        tvPaddingDp.text = getString(R.string.dc_padding_value_dp, initialPadding)

        val initialOpacity = if (isPureM3) 100 else WidgetPrefs.getDesignerClockBgOpacityPct(this, appWidgetId)
        sliderOpacity.value = initialOpacity.toFloat()
        tvOpacityPct.text = getString(R.string.surface_opacity_value_pct, initialOpacity)

        when (WidgetPrefs.getTextContrastMode(this, appWidgetId)) {
            WidgetPrefs.TEXT_CONTRAST_LIGHT -> rgContrast.check(R.id.rb_dc_contrast_light)
            WidgetPrefs.TEXT_CONTRAST_DARK -> rgContrast.check(R.id.rb_dc_contrast_dark)
            else -> rgContrast.check(R.id.rb_dc_contrast_auto)
        }

        fun refreshWorldLabels() {
            val citySummary = selectedWorldCities.joinToString(", ") {
                DesignerClockCatalog.resolveCityLabel(it)
            }
            btnWorldCities.text = getString(R.string.dc_world_cities_summary, citySummary)
            btnCircleCity.text = getString(
                R.string.dc_circle_city_summary,
                DesignerClockCatalog.resolveCityLabel(selectedCircleZone),
            )
            worldSection.visibility = if (rgMode.checkedRadioButtonId == R.id.rb_dc_world) {
                View.VISIBLE
            } else {
                View.GONE
            }
            variationSection.visibility = if (rgShape.checkedRadioButtonId == R.id.rb_dc_circle) {
                View.GONE
            } else {
                View.VISIBLE
            }
        }

        fun refreshPreview() {
            val font = DesignerClockCatalog.DesignerClockFont.fromId(selectedFontId)
            val tf = DesignerClockCatalog.loadTypeface(this, font)
            btnPickFont.text = getString(R.string.dc_font_summary, font.title, font.styleTag)
            btnPickFont.typeface = tf

            tvPreviewTop.typeface = tf
            tvPreviewTime.typeface = tf
            tvPreviewDate.typeface = tf

            val isCircle = rgShape.checkedRadioButtonId == R.id.rb_dc_circle
            previewCard.radius = resources.displayMetrics.density * if (isCircle) 56f else 22f
            val alphaVal = if (isPureM3) 255 else (25 + (sliderOpacity.value / 100f) * 230f).roundToInt().coerceIn(25, 255)
            previewCard.setCardBackgroundColor(previewCard.cardBackgroundColor.withAlpha(alphaVal))
            val prevPadPx = (sliderPadding.value * resources.displayMetrics.density).roundToInt()
            previewCard.setContentPadding(prevPadPx, prevPadPx, prevPadPx, prevPadPx)

            val modeId = rgMode.checkedRadioButtonId
            val modeLabel = when (modeId) {
                R.id.rb_dc_analog -> getString(R.string.dc_mode_analog)
                R.id.rb_dc_world -> if (isCircle) {
                    DesignerClockCatalog.resolveCityLabel(selectedCircleZone)
                } else {
                    selectedWorldCities.take(3).joinToString(" • ") {
                        DesignerClockCatalog.resolveCityLabel(it)
                    }
                }
                else -> if (switchCity.isChecked) {
                    DesignerClockCatalog.resolveCityLabel(DesignerClockCatalog.LOCAL_ZONE_KEY)
                } else {
                    getString(R.string.dc_mode_digital)
                }
            }
            val shapeTag = if (isCircle) getString(R.string.dc_shape_circle) else getString(R.string.dc_shape_square)
            tvPreviewTop.text = if (switchCity.isChecked || modeId == R.id.rb_dc_world) {
                "$modeLabel • $shapeTag"
            } else {
                shapeTag
            }

            val now = Date()
            val fmtId = rgFormat.checkedRadioButtonId
            val is24 = fmtId == R.id.rb_dc_fmt_24h ||
                (fmtId == R.id.rb_dc_fmt_auto && android.text.format.DateFormat.is24HourFormat(this))
            val useAmPm = switchAmPm.isChecked && !is24
            val timePattern = buildString {
                append(if (is24) "HH:mm" else "h:mm")
                if (useAmPm) append(" a")
            }
            val formattedTime = SimpleDateFormat(timePattern, Locale.getDefault()).format(now)
            tvPreviewTime.text = if (modeId == R.id.rb_dc_analog) {
                if (switchSeconds.isChecked) "Dial + Live Seconds • $formattedTime" else "Analog Dial • $formattedTime"
            } else {
                formattedTime
            }
            tvPreviewTime.textSize = if (modeId == R.id.rb_dc_analog) 18f else 32f

            val datePattern = when {
                switchDay.isChecked && switchMonth.isChecked -> "EEE, d MMM"
                switchDay.isChecked -> "EEEE"
                switchMonth.isChecked -> "d MMM"
                else -> null
            }
            if (datePattern != null) {
                tvPreviewDate.visibility = View.VISIBLE
                tvPreviewDate.text = SimpleDateFormat(datePattern, Locale.getDefault()).format(now)
            } else {
                tvPreviewDate.visibility = View.GONE
            }
            refreshWorldLabels()
        }

        refreshPreview()

        rgMode.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        rgShape.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        rgVariation.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        rgFormat.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        switchAmPm.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        switchDay.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        switchMonth.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        switchSeconds.setOnCheckedChangeListener { _, _ -> refreshPreview() }
        switchCity.setOnCheckedChangeListener { _, _ -> refreshPreview() }

        sliderPadding.addOnChangeListener { _, value, _ ->
            val dp = value.roundToInt().coerceIn(2, 24)
            tvPaddingDp.text = getString(R.string.dc_padding_value_dp, dp)
            refreshPreview()
        }

        sliderOpacity.addOnChangeListener { _, value, _ ->
            val pct = value.roundToInt().coerceIn(0, 100)
            tvOpacityPct.text = getString(R.string.surface_opacity_value_pct, pct)
            refreshPreview()
        }

        fun setOpacityPreset(pct: Int) {
            sliderOpacity.value = pct.toFloat()
            tvOpacityPct.text = getString(R.string.surface_opacity_value_pct, pct)
            refreshPreview()
        }
        findViewById<MaterialButton>(R.id.btn_dc_op_0).setOnClickListener { setOpacityPreset(0) }
        findViewById<MaterialButton>(R.id.btn_dc_op_35).setOnClickListener { setOpacityPreset(35) }
        findViewById<MaterialButton>(R.id.btn_dc_op_65).setOnClickListener { setOpacityPreset(65) }
        findViewById<MaterialButton>(R.id.btn_dc_op_100).setOnClickListener { setOpacityPreset(100) }

        btnPickFont.setOnClickListener {
            showFontPickerDialog { fontId ->
                selectedFontId = fontId
                refreshPreview()
            }
        }

        btnWorldCities.setOnClickListener {
            showWorldCitiesMultiPicker {
                refreshPreview()
            }
        }

        btnCircleCity.setOnClickListener {
            showCircleCityPicker {
                refreshPreview()
            }
        }

        findViewById<MaterialButton>(R.id.btn_dc_save).setOnClickListener {
            val mode = when (rgMode.checkedRadioButtonId) {
                R.id.rb_dc_analog -> WidgetPrefs.DC_MODE_ANALOG
                R.id.rb_dc_world -> WidgetPrefs.DC_MODE_WORLD
                else -> WidgetPrefs.DC_MODE_DIGITAL
            }
            val shape = if (rgShape.checkedRadioButtonId == R.id.rb_dc_circle) {
                WidgetPrefs.SHAPE_CIRCLE
            } else {
                WidgetPrefs.SHAPE_AUTO
            }
            val layoutStyle = when (rgVariation.checkedRadioButtonId) {
                R.id.rb_dc_var_stacked -> WidgetPrefs.DC_LAYOUT_STACKED
                R.id.rb_dc_var_split -> WidgetPrefs.DC_LAYOUT_SPLIT
                else -> WidgetPrefs.DC_LAYOUT_AUTO
            }
            val timeFormat = when (rgFormat.checkedRadioButtonId) {
                R.id.rb_dc_fmt_12h -> WidgetPrefs.DC_TIME_FORMAT_12H
                R.id.rb_dc_fmt_24h -> WidgetPrefs.DC_TIME_FORMAT_24H
                else -> WidgetPrefs.DC_TIME_FORMAT_AUTO
            }
            val themeMode = when (rgTheme.checkedRadioButtonId) {
                R.id.rb_dc_theme_light -> WidgetPrefs.THEME_LIGHT
                R.id.rb_dc_theme_dark -> WidgetPrefs.THEME_DARK
                else -> WidgetPrefs.THEME_AUTO
            }
            WidgetPrefs.setRingerTheme(this, themeMode)

            val contrastMode = when (rgContrast.checkedRadioButtonId) {
                R.id.rb_dc_contrast_light -> WidgetPrefs.TEXT_CONTRAST_LIGHT
                R.id.rb_dc_contrast_dark -> WidgetPrefs.TEXT_CONTRAST_DARK
                else -> WidgetPrefs.TEXT_CONTRAST_AUTO
            }
            val opacityPct = if (isPureM3) 100 else sliderOpacity.value.roundToInt().coerceIn(0, 100)
            val contentPaddingDp = sliderPadding.value.roundToInt().coerceIn(2, 24)

            WidgetPrefs.saveDesignerClockConfig(
                context = this,
                widgetId = appWidgetId,
                mode = mode,
                shape = shape,
                layoutStyle = layoutStyle,
                fontId = selectedFontId,
                timeFormat = timeFormat,
                showAmPm = switchAmPm.isChecked,
                showDay = switchDay.isChecked,
                showMonth = switchMonth.isChecked,
                showSeconds = switchSeconds.isChecked,
                showCity = switchCity.isChecked,
                contentPaddingDp = contentPaddingDp,
                worldCities = selectedWorldCities,
                circleZone = selectedCircleZone,
                bgOpacityPct = opacityPct,
                textContrast = if (isPureM3) WidgetPrefs.TEXT_CONTRAST_AUTO else contrastMode,
            )

            WidgetRenderExecutor.launchRender {
                BaseDesignerClockWidgetProvider.updateAllActive(applicationContext)
            }
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                setResult(
                    RESULT_OK,
                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                )
            }
            finish()
        }
    }

    private fun showFontPickerDialog(onPicked: (Int) -> Unit) {
        val fonts = DesignerClockCatalog.DesignerClockFont.entries
        val adapter = object : ArrayAdapter<DesignerClockCatalog.DesignerClockFont>(
            this,
            android.R.layout.simple_list_item_2,
            android.R.id.text1,
            fonts,
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: LayoutInflater.from(context)
                    .inflate(android.R.layout.simple_list_item_2, parent, false)
                val font = fonts[position]
                val tf = DesignerClockCatalog.loadTypeface(context, font)
                val t1 = view.findViewById<TextView>(android.R.id.text1)
                val t2 = view.findViewById<TextView>(android.R.id.text2)
                t1.text = "10:42  •  ${font.title}"
                t1.typeface = tf
                t1.textSize = 18f
                t2.text = if (font.id == selectedFontId) "${font.styleTag}  (Selected)" else font.styleTag
                t2.textSize = 12f
                return view
            }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dc_config_font)
            .setAdapter(adapter) { _, which ->
                onPicked(fonts[which].id)
            }
            .show()
    }

    private fun showWorldCitiesMultiPicker(onDone: () -> Unit) {
        val all = DesignerClockCatalog.WORLD_CITIES
        val labels = all.map { "${it.city} (${it.code})" }.toTypedArray()
        val checked = BooleanArray(all.size) { idx ->
            selectedWorldCities.contains(all[idx].zoneKey)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dc_world_cities_dialog_title)
            .setMultiChoiceItems(labels, checked) { dialog, which, isChecked ->
                if (isChecked) {
                    val count = checked.count { it }
                    if (count > 4) {
                        checked[which] = false
                        (dialog as? androidx.appcompat.app.AlertDialog)
                            ?.listView
                            ?.setItemChecked(which, false)
                        Toast.makeText(this, R.string.dc_world_max_4, Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val chosen = mutableListOf<String>()
                for (i in all.indices) {
                    if (checked[i]) chosen.add(all[i].zoneKey)
                }
                if (chosen.isEmpty()) {
                    chosen.add(DesignerClockCatalog.LOCAL_ZONE_KEY)
                    Toast.makeText(this, R.string.dc_world_min_1, Toast.LENGTH_SHORT).show()
                }
                selectedWorldCities = chosen
                onDone()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showCircleCityPicker(onDone: () -> Unit) {
        val all = DesignerClockCatalog.WORLD_CITIES
        val labels = all.map { "${it.city} (${DesignerClockCatalog.formatRelativeDiff(it.zoneKey)})" }.toTypedArray()
        val curIdx = all.indexOfFirst { it.zoneKey == selectedCircleZone }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dc_circle_city_pick)
            .setSingleChoiceItems(labels, curIdx) { dialog, which ->
                selectedCircleZone = all[which].zoneKey
                dialog.dismiss()
                onDone()
            }
            .show()
    }
}
