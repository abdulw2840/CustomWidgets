package com.customwidgets.app.widgets.tictactoe

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.RadioGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.customwidgets.app.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch

/** Configuration screen for XOXO Tic-Tac-Toe (Material You). */
class TicTacToeConfigActivity : AppCompatActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContentView(R.layout.activity_tictactoe_config)

        val rgMode = findViewById<RadioGroup>(R.id.rg_ttt_mode)
        val rgDiff = findViewById<RadioGroup>(R.id.rg_ttt_difficulty)
        val switchScore = findViewById<MaterialSwitch>(R.id.switch_ttt_scoreboard)
        val switchHaptics = findViewById<MaterialSwitch>(R.id.switch_ttt_haptics)

        rgMode.check(
            if (TicTacToeWidgetProvider.isAiMode(this, appWidgetId)) R.id.rb_ttt_ai else R.id.rb_ttt_2p,
        )
        rgDiff.check(
            if (TicTacToeWidgetProvider.isUnbeatable(this, appWidgetId)) {
                R.id.rb_ttt_unbeatable
            } else {
                R.id.rb_ttt_balanced
            },
        )
        switchScore.isChecked = TicTacToeWidgetProvider.isShowScoreboard(this, appWidgetId)
        switchHaptics.isChecked = TicTacToeWidgetProvider.isHapticsOn(this, appWidgetId)

        findViewById<MaterialButton>(R.id.btn_ttt_reset_scores).setOnClickListener {
            TicTacToeWidgetProvider.resetScores(this, appWidgetId)
            TicTacToeWidgetProvider.refreshWidget(this, appWidgetId)
            Toast.makeText(this, R.string.ttt_scores_cleared, Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialButton>(R.id.btn_ttt_save).setOnClickListener {
            val aiMode = rgMode.checkedRadioButtonId == R.id.rb_ttt_ai
            val unbeatable = rgDiff.checkedRadioButtonId == R.id.rb_ttt_unbeatable
            TicTacToeWidgetProvider.prefs(this).edit()
                .putBoolean("ai_$appWidgetId", aiMode)
                .putBoolean("unbeatable_$appWidgetId", unbeatable)
                .putBoolean("show_score_$appWidgetId", switchScore.isChecked)
                .putBoolean("haptics_$appWidgetId", switchHaptics.isChecked)
                .apply()

            TicTacToeWidgetProvider.refreshWidget(this, appWidgetId)
            setResult(
                RESULT_OK,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
            )
            finish()
        }
    }
}
