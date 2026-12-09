package com.customwidgets.app

import com.customwidgets.app.prefs.WidgetPrefs
import com.customwidgets.app.widgets.boost.BoostController
import com.customwidgets.app.widgets.calculator.CalculatorEngine
import com.customwidgets.app.widgets.focus.FocusTimerController
import com.customwidgets.app.widgets.tictactoe.TicTacToeEngine
import com.customwidgets.app.widgets.vitals.VitalsController
import com.customwidgets.app.widgets.weather.WeatherFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetHelpersTest {

    @Test
    fun surfaceDefaultOpacitiesMatchMode() {
        assertEquals(100, WidgetPrefs.getDefaultOpacityPct(WidgetPrefs.SURFACE_MODE_SOLID))
        assertEquals(50, WidgetPrefs.getDefaultOpacityPct(WidgetPrefs.SURFACE_MODE_TRANSLUCENT))
        assertEquals(38, WidgetPrefs.getDefaultOpacityPct(WidgetPrefs.SURFACE_MODE_LIQUID_GLASS))
    }

    @Test
    fun boostFormatSizeShortFormatsUnitsCleanly() {
        assertEquals("0 KB", BoostController.formatSizeShort(-40L))
        assertEquals("512 KB", BoostController.formatSizeShort(512L * 1024L))
        assertEquals("156 MB", BoostController.formatSizeShort(156L * 1024L * 1024L))
        assertEquals("2.5 GB", BoostController.formatSizeShort((2.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun focusFormatDurationRoundsUpSecondsCleanly() {
        assertEquals("25:00", FocusTimerController.formatDuration(25L * 60_000L))
        assertEquals("00:05", FocusTimerController.formatDuration(4_200L))
        assertEquals("00:00", FocusTimerController.formatDuration(0L))
    }

    @Test
    fun vitalsFormatTempSupportsCelsiusAndFahrenheit() {
        assertEquals("36.5°C", VitalsController.formatTemp(36.5f, fahrenheit = false))
        assertEquals("98°F", VitalsController.formatTemp(36.67f, fahrenheit = true))
    }

    @Test
    fun weatherForecastRoundTripsCleanly() {
        val sample = listOf(
            WeatherFormatter.ForecastDay("Today", 0, "31°", "22°"),
            WeatherFormatter.ForecastDay("Tue", 61, "28°", "20°"),
            WeatherFormatter.ForecastDay("Wed", 95, "26°", "19°"),
        )
        val encoded = WeatherFormatter.encodeForecast(sample)
        val decoded = WeatherFormatter.decodeForecast(encoded)
        assertEquals(sample, decoded)
        assertEquals("Today", WeatherFormatter.formatDayLabel("2026-12-07", 0))
        assertTrue(WeatherFormatter.formatDayLabel("2026-12-08", 1).isNotBlank())
    }

    @Test
    fun ticTacToeDetectsWinAndAiBlocksImmediateThreat() {
        val board = CharArray(9) { TicTacToeEngine.EMPTY }
        board[0] = TicTacToeEngine.PLAYER_X
        board[1] = TicTacToeEngine.PLAYER_X
        val move = TicTacToeEngine.chooseAiMove(board, TicTacToeEngine.PLAYER_O, unbeatable = true)
        assertEquals(2, move)

        board[2] = TicTacToeEngine.PLAYER_X
        val result = TicTacToeEngine.evaluate(board)
        assertEquals(TicTacToeEngine.PLAYER_X, result.winner)
        assertEquals(listOf(0, 1, 2), result.winLine)
    }

    @Test
    fun calculatorRespectsPrecedencePercentBackspaceAndDivideByZero() {
        var s = CalculatorEngine.State()
        for (k in listOf("2", "+", "3", "*", "4", "=")) {
            s = CalculatorEngine.pressKey(s, k)
        }
        assertEquals("14", s.display)

        s = CalculatorEngine.pressKey(s, "AC")
        for (k in listOf("5", "0", "PCT")) {
            s = CalculatorEngine.pressKey(s, k)
        }
        assertEquals("0.5", s.display)

        s = CalculatorEngine.pressKey(s, "BKSP")
        assertEquals("0.", s.display)

        s = CalculatorEngine.pressKey(CalculatorEngine.State(), "8")
        s = CalculatorEngine.pressKey(s, "/")
        s = CalculatorEngine.pressKey(s, "0")
        s = CalculatorEngine.pressKey(s, "=")
        assertTrue(s.isError)
        assertEquals("Error", s.display)
    }
}
