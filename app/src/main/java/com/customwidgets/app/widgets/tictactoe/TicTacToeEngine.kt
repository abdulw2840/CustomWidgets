package com.customwidgets.app.widgets.tictactoe

import kotlin.random.Random

/** Pure Kotlin Tic-Tac-Toe rules and minimax AI solver. */
object TicTacToeEngine {

    private val WIN_LINES = arrayOf(
        intArrayOf(0, 1, 2),
        intArrayOf(3, 4, 5),
        intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6),
        intArrayOf(1, 4, 7),
        intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8),
        intArrayOf(2, 4, 6),
    )

    data class WinResult(
        val winner: Char,
        val line: IntArray,
    )

    fun findWinner(board: CharArray): WinResult? {
        for (line in WIN_LINES) {
            val a = board[line[0]]
            if (a != '.' && a == board[line[1]] && a == board[line[2]]) {
                return WinResult(a, line)
            }
        }
        return null
    }

    fun isBoardFull(board: CharArray): Boolean = board.none { it == '.' }

    fun chooseAiMove(
        board: CharArray,
        aiMark: Char = 'O',
        unbeatable: Boolean = false,
        random: Random = Random.Default,
    ): Int {
        val empty = board.indices.filter { board[it] == '.' }
        if (empty.isEmpty()) return -1

        val humanMark = if (aiMark == 'O') 'X' else 'O'

        // Always take an immediate winning move
        for (idx in empty) {
            board[idx] = aiMark
            val wins = findWinner(board)?.winner == aiMark
            board[idx] = '.'
            if (wins) return idx
        }

        // Always block an immediate opponent win unless balanced playful slip (15%)
        for (idx in empty) {
            board[idx] = humanMark
            val humanWins = findWinner(board)?.winner == humanMark
            board[idx] = '.'
            if (humanWins && (unbeatable || random.nextFloat() > 0.15f)) {
                return idx
            }
        }

        if (!unbeatable && random.nextFloat() < 0.28f) {
            return empty[random.nextInt(empty.size)]
        }

        var bestScore = Int.MIN_VALUE
        var bestMove = empty.first()
        for (idx in empty) {
            board[idx] = aiMark
            val score = minimax(board, depth = 0, isMaximizing = false, aiMark = aiMark, humanMark = humanMark)
            board[idx] = '.'
            if (score > bestScore) {
                bestScore = score
                bestMove = idx
            }
        }
        return bestMove
    }

    private fun minimax(
        board: CharArray,
        depth: Int,
        isMaximizing: Boolean,
        aiMark: Char,
        humanMark: Char,
    ): Int {
        val win = findWinner(board)
        if (win != null) {
            return if (win.winner == aiMark) 10 - depth else depth - 10
        }
        if (isBoardFull(board)) return 0

        var best = if (isMaximizing) Int.MIN_VALUE else Int.MAX_VALUE
        for (i in 0 until 9) {
            if (board[i] != '.') continue
            board[i] = if (isMaximizing) aiMark else humanMark
            val score = minimax(board, depth + 1, !isMaximizing, aiMark, humanMark)
            board[i] = '.'
            best = if (isMaximizing) maxOf(best, score) else minOf(best, score)
        }
        return best
    }
}
