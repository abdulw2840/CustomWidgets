package com.customwidgets.app.widgets.tictactoe

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.customwidgets.app.R
import com.customwidgets.app.widgets.WidgetHaptics
import com.customwidgets.app.widgets.WidgetMaterialYouPalette
import com.customwidgets.app.widgets.WidgetSizeUtils
import kotlin.math.min

/**
 * Interactive Material You 3 Expressive XOXO Tic-Tac-Toe home screen widget.
 * Supports vs Smart AI and 2-Player pass-and-play with zero-overhead RemoteViews updates.
 */
class TicTacToeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id ->
            val opts = appWidgetManager.getAppWidgetOptions(id)
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, id, opts))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetId, newOptions))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val ed = prefs(context).edit()
        appWidgetIds.forEach { id ->
            ed.remove("board_$id")
                .remove("turn_$id")
                .remove("ai_$id")
                .remove("unbeatable_$id")
                .remove("score_x_$id")
                .remove("score_o_$id")
                .remove("score_d_$id")
                .remove("show_score_$id")
                .remove("haptics_$id")
        }
        ed.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        when (intent.action) {
            ACTION_CELL_TAP -> {
                val cell = intent.getIntExtra(EXTRA_CELL, -1)
                if (cell in 0..8) {
                    handleCellTap(context, widgetId, cell)
                }
            }

            ACTION_RESET -> {
                if (isHapticsOn(context, widgetId)) WidgetHaptics.tap(context, strong = false)
                resetBoard(context, widgetId)
                refreshWidget(context, widgetId)
            }

            ACTION_TOGGLE_MODE -> {
                if (isHapticsOn(context, widgetId)) WidgetHaptics.tap(context, strong = false)
                val sp = prefs(context)
                val nextAi = !isAiMode(context, widgetId)
                sp.edit().putBoolean("ai_$widgetId", nextAi).apply()
                resetBoard(context, widgetId)
                refreshWidget(context, widgetId)
            }
        }
    }

    private fun handleCellTap(context: Context, widgetId: Int, cell: Int) {
        val sp = prefs(context)
        val board = readBoard(sp, widgetId)
        val existingWin = TicTacToeEngine.findWinner(board)
        if (existingWin != null || TicTacToeEngine.isBoardFull(board)) {
            if (isHapticsOn(context, widgetId)) WidgetHaptics.tap(context, strong = false)
            resetBoard(context, widgetId)
            refreshWidget(context, widgetId)
            return
        }
        if (board[cell] != '.') return

        val turn = (sp.getString("turn_$widgetId", "X") ?: "X").firstOrNull() ?: 'X'
        board[cell] = turn

        val afterMoveWin = TicTacToeEngine.findWinner(board)
        if (afterMoveWin != null) {
            if (isHapticsOn(context, widgetId)) WidgetHaptics.complete(context)
            recordOutcome(sp, widgetId, afterMoveWin.winner)
            sp.edit().putString("board_$widgetId", String(board)).apply()
            refreshWidget(context, widgetId)
            return
        }
        if (TicTacToeEngine.isBoardFull(board)) {
            if (isHapticsOn(context, widgetId)) WidgetHaptics.tap(context, strong = false)
            recordOutcome(sp, widgetId, '.')
            sp.edit().putString("board_$widgetId", String(board)).apply()
            refreshWidget(context, widgetId)
            return
        }

        if (isAiMode(context, widgetId) && turn == 'X') {
            val aiCell = TicTacToeEngine.chooseAiMove(board, 'O', isUnbeatable(context, widgetId))
            if (aiCell in 0..8) {
                board[aiCell] = 'O'
            }
            val aiWin = TicTacToeEngine.findWinner(board)
            when {
                aiWin != null -> {
                    if (isHapticsOn(context, widgetId)) WidgetHaptics.complete(context)
                    recordOutcome(sp, widgetId, aiWin.winner)
                }
                TicTacToeEngine.isBoardFull(board) -> {
                    if (isHapticsOn(context, widgetId)) WidgetHaptics.tap(context, strong = false)
                    recordOutcome(sp, widgetId, '.')
                }
                else -> {
                    if (isHapticsOn(context, widgetId)) WidgetHaptics.tap(context, strong = false)
                }
            }
            sp.edit()
                .putString("board_$widgetId", String(board))
                .putString("turn_$widgetId", "X")
                .apply()
        } else {
            if (isHapticsOn(context, widgetId)) WidgetHaptics.tap(context, strong = false)
            val nextTurn = if (turn == 'X') "O" else "X"
            sp.edit()
                .putString("board_$widgetId", String(board))
                .putString("turn_$widgetId", nextTurn)
                .apply()
        }
        refreshWidget(context, widgetId)
    }

    private fun recordOutcome(sp: SharedPreferences, widgetId: Int, winner: Char) {
        val key = when (winner) {
            'X' -> "score_x_$widgetId"
            'O' -> "score_o_$widgetId"
            else -> "score_d_$widgetId"
        }
        sp.edit().putInt(key, sp.getInt(key, 0) + 1).apply()
    }

    companion object {
        const val ACTION_CELL_TAP = "com.customwidgets.app.action.TTT_CELL_TAP"
        const val ACTION_RESET = "com.customwidgets.app.action.TTT_RESET"
        const val ACTION_TOGGLE_MODE = "com.customwidgets.app.action.TTT_TOGGLE_MODE"
        private const val EXTRA_CELL = "extra_ttt_cell"

        private val CELL_IDS = intArrayOf(
            R.id.ttt_cell_0, R.id.ttt_cell_1, R.id.ttt_cell_2,
            R.id.ttt_cell_3, R.id.ttt_cell_4, R.id.ttt_cell_5,
            R.id.ttt_cell_6, R.id.ttt_cell_7, R.id.ttt_cell_8,
        )

        fun prefs(context: Context): SharedPreferences =
            context.applicationContext.getSharedPreferences("ttt_prefs", Context.MODE_PRIVATE)

        fun isAiMode(context: Context, id: Int): Boolean =
            prefs(context).getBoolean("ai_$id", true)

        fun isUnbeatable(context: Context, id: Int): Boolean =
            prefs(context).getBoolean("unbeatable_$id", false)

        fun isShowScoreboard(context: Context, id: Int): Boolean =
            prefs(context).getBoolean("show_score_$id", true)

        fun isHapticsOn(context: Context, id: Int): Boolean =
            prefs(context).getBoolean("haptics_$id", true)

        fun resetBoard(context: Context, id: Int) {
            prefs(context).edit()
                .putString("board_$id", ".........")
                .putString("turn_$id", "X")
                .apply()
        }

        fun resetScores(context: Context, id: Int) {
            prefs(context).edit()
                .putInt("score_x_$id", 0)
                .putInt("score_o_$id", 0)
                .putInt("score_d_$id", 0)
                .apply()
        }

        fun refreshWidget(context: Context, id: Int) {
            val app = context.applicationContext
            val mgr = AppWidgetManager.getInstance(app) ?: return
            val opts = mgr.getAppWidgetOptions(id)
            mgr.updateAppWidget(id, buildRemoteViews(app, id, opts))
        }

        fun updateAllActive(context: Context) {
            val app = context.applicationContext
            val mgr = AppWidgetManager.getInstance(app) ?: return
            val ids = mgr.getAppWidgetIds(ComponentName(app, TicTacToeWidgetProvider::class.java))
            ids.forEach { id ->
                mgr.updateAppWidget(id, buildRemoteViews(app, id, mgr.getAppWidgetOptions(id)))
            }
        }

        private fun readBoard(sp: SharedPreferences, widgetId: Int): CharArray {
            val raw = sp.getString("board_$widgetId", ".........") ?: "........."
            val arr = raw.padEnd(9, '.').take(9).toCharArray()
            for (i in arr.indices) {
                if (arr[i] != 'X' && arr[i] != 'O') arr[i] = '.'
            }
            return arr
        }

        private fun buildRemoteViews(
            context: Context,
            widgetId: Int,
            options: Bundle?,
        ): RemoteViews {
            val sp = prefs(context)
            val board = readBoard(sp, widgetId)
            val win = TicTacToeEngine.findWinner(board)
            val draw = win == null && TicTacToeEngine.isBoardFull(board)
            val turn = (sp.getString("turn_$widgetId", "X") ?: "X").firstOrNull() ?: 'X'
            val aiMode = isAiMode(context, widgetId)
            val palette = WidgetMaterialYouPalette.resolve(context)

            val rv = RemoteViews(context.packageName, R.layout.tictactoe_widget)

            val (boxW, boxH) = WidgetSizeUtils.resolveBoxDp(context, options, 190f, 190f)
            val minDim = min(boxW, boxH)
            val cellPadPx = ((minDim * 0.048f).coerceIn(6f, 16f) * context.resources.displayMetrics.density).toInt()

            val winSet = win?.line?.toSet().orEmpty()
            for (i in 0 until 9) {
                val cellId = CELL_IDS[i]
                rv.setViewPadding(cellId, cellPadPx, cellPadPx, cellPadPx, cellPadPx)
                val isWinCell = i in winSet
                when (board[i]) {
                    'X' -> {
                        rv.setInt(
                            cellId,
                            "setBackgroundResource",
                            if (isWinCell) R.drawable.ttt_cell_win_x_bg else R.drawable.ttt_cell_x_bg,
                        )
                        rv.setImageViewResource(cellId, R.drawable.ttt_ic_x)
                        rv.setInt(
                            cellId,
                            "setColorFilter",
                            if (isWinCell) palette.onPrimary else palette.onPrimaryContainer,
                        )
                    }

                    'O' -> {
                        rv.setInt(
                            cellId,
                            "setBackgroundResource",
                            if (isWinCell) R.drawable.ttt_cell_win_o_bg else R.drawable.ttt_cell_o_bg,
                        )
                        rv.setImageViewResource(cellId, R.drawable.ttt_ic_o)
                        rv.setInt(
                            cellId,
                            "setColorFilter",
                            if (isWinCell) palette.onTertiary else palette.onTertiaryContainer,
                        )
                    }

                    else -> {
                        rv.setInt(cellId, "setBackgroundResource", R.drawable.ttt_cell_empty_bg)
                        rv.setImageViewResource(cellId, android.R.color.transparent)
                    }
                }
                rv.setOnClickPendingIntent(
                    cellId,
                    actionIntent(context, widgetId, ACTION_CELL_TAP, widgetId * 20 + i) {
                        putExtra(EXTRA_CELL, i)
                    },
                )
            }

            // Status pill
            val statusText = when {
                win != null -> context.getString(
                    if (win.winner == 'X') R.string.ttt_x_wins else R.string.ttt_o_wins,
                )
                draw -> context.getString(R.string.ttt_draw)
                turn == 'X' -> context.getString(R.string.ttt_turn_x)
                else -> context.getString(R.string.ttt_turn_o)
            }
            rv.setTextViewText(R.id.ttt_status, statusText)
            when {
                win?.winner == 'X' -> {
                    rv.setInt(R.id.ttt_status, "setBackgroundResource", R.drawable.m3_you_pill_primary_solid_bg)
                    rv.setTextColor(R.id.ttt_status, palette.onPrimary)
                }
                win?.winner == 'O' -> {
                    rv.setInt(R.id.ttt_status, "setBackgroundResource", R.drawable.m3_you_pill_tertiary_solid_bg)
                    rv.setTextColor(R.id.ttt_status, palette.onTertiary)
                }
                draw -> {
                    rv.setInt(R.id.ttt_status, "setBackgroundResource", R.drawable.m3_you_pill_secondary_bg)
                    rv.setTextColor(R.id.ttt_status, palette.onSecondaryContainer)
                }
                turn == 'O' -> {
                    rv.setInt(R.id.ttt_status, "setBackgroundResource", R.drawable.m3_you_pill_tertiary_bg)
                    rv.setTextColor(R.id.ttt_status, palette.onTertiaryContainer)
                }
                else -> {
                    rv.setInt(R.id.ttt_status, "setBackgroundResource", R.drawable.m3_you_pill_primary_bg)
                    rv.setTextColor(R.id.ttt_status, palette.onPrimaryContainer)
                }
            }

            rv.setTextViewText(R.id.ttt_mode_chip, if (aiMode) "AI" else "2P")
            rv.setOnClickPendingIntent(
                R.id.ttt_mode_chip,
                actionIntent(context, widgetId, ACTION_TOGGLE_MODE, widgetId * 20 + 11),
            )

            rv.setInt(R.id.ttt_reset, "setColorFilter", palette.onSurfaceVariant)
            rv.setOnClickPendingIntent(
                R.id.ttt_reset,
                actionIntent(context, widgetId, ACTION_RESET, widgetId * 20 + 12),
            )

            val showScore = isShowScoreboard(context, widgetId) && boxH >= 150f
            rv.setViewVisibility(R.id.ttt_score, if (showScore) View.VISIBLE else View.GONE)
            if (showScore) {
                val xW = sp.getInt("score_x_$widgetId", 0)
                val dW = sp.getInt("score_d_$widgetId", 0)
                val oW = sp.getInt("score_o_$widgetId", 0)
                rv.setTextViewText(R.id.ttt_score, "X $xW  •  Draw $dW  •  O $oW")
            }

            return rv
        }

        private inline fun actionIntent(
            context: Context,
            widgetId: Int,
            actionName: String,
            requestCode: Int,
            extras: Intent.() -> Unit = {},
        ): PendingIntent {
            val intent = Intent(context, TicTacToeWidgetProvider::class.java).apply {
                action = actionName
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                extras()
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
