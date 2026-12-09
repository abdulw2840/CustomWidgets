package com.customwidgets.app.widgets.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Pure Kotlin calculator state machine supporting operator precedence (×/÷ before +/−),
 * percentage conversion, backspace, decimal entry, and clean BigDecimal formatting.
 */
object CalculatorEngine {

    private val MC = MathContext(12, RoundingMode.HALF_UP)

    data class State(
        val expression: String = "",
        val display: String = "0",
        val justEvaluated: Boolean = false,
        val isError: Boolean = false
    )

    fun pressKey(state: State, key: String): State {
        if (key == "AC") return State()

        if (state.isError) {
            return if (key in DIGITS || key == ".") {
                pressKey(State(), key)
            } else {
                state
            }
        }

        return when (key) {
            in DIGITS -> appendDigit(state, key)
            "." -> appendDot(state)
            "BKSP" -> backspace(state)
            "PCT" -> applyPercent(state)
            "+", "-", "*", "/" -> applyOperator(state, key)
            "=" -> evaluate(state)
            else -> state
        }
    }

    private fun appendDigit(state: State, digit: String): State {
        val base = if (state.justEvaluated) "" else state.expression
        val lastToken = currentNumberToken(base)
        val nextExpr = when {
            lastToken == "0" && digit == "0" -> base
            lastToken == "0" && digit != "0" -> base.dropLast(1) + digit
            else -> base + digit
        }
        return state.copy(
            expression = nextExpr,
            display = computeLiveDisplay(nextExpr),
            justEvaluated = false
        )
    }

    private fun appendDot(state: State): State {
        val base = if (state.justEvaluated) "" else state.expression
        val lastToken = currentNumberToken(base)
        if (lastToken.contains('.')) return state
        val nextExpr = if (lastToken.isEmpty()) "${base}0." else "$base."
        return state.copy(
            expression = nextExpr,
            display = currentNumberToken(nextExpr),
            justEvaluated = false
        )
    }

    private fun backspace(state: State): State {
        if (state.justEvaluated) return State()
        if (state.expression.isEmpty()) return State()
        val nextExpr = state.expression.dropLast(1)
        return if (nextExpr.isEmpty()) {
            State()
        } else {
            state.copy(
                expression = nextExpr,
                display = computeLiveDisplay(nextExpr),
                justEvaluated = false
            )
        }
    }

    private fun applyPercent(state: State): State {
        if (state.expression.isEmpty()) return state
        val last = state.expression.last()
        if (last in OPS) return state
        val token = currentNumberToken(state.expression)
        if (token.isEmpty()) return state
        val num = token.toBigDecimalOrNull() ?: return state
        val pct = formatNumber(num.divide(BigDecimal(100), MC))
        val prefix = state.expression.dropLast(token.length)
        val nextExpr = prefix + pct
        return state.copy(
            expression = nextExpr,
            display = pct,
            justEvaluated = false
        )
    }

    private fun applyOperator(state: State, op: String): State {
        val base = state.expression.ifEmpty {
            if (state.display != "0") state.display else "0"
        }
        val nextExpr = if (base.last() in OPS) {
            base.dropLast(1) + op
        } else {
            base + op
        }
        return state.copy(
            expression = nextExpr,
            display = formatDisplayExpr(nextExpr),
            justEvaluated = false
        )
    }

    private fun evaluate(state: State): State {
        val expr = state.expression.trimEnd { it in OPS }
        if (expr.isEmpty()) return state
        val result = evalExpression(expr) ?: return State(
            expression = "",
            display = "Error",
            justEvaluated = true,
            isError = true
        )
        val formatted = formatNumber(result)
        return State(
            expression = formatted,
            display = formatted,
            justEvaluated = true,
            isError = false
        )
    }

    private fun computeLiveDisplay(expr: String): String {
        if (expr.isEmpty()) return "0"
        if (expr.last() in OPS) return formatDisplayExpr(expr)
        val hasOp = expr.drop(1).any { it in OPS }
        if (!hasOp) return expr
        val evaluated = evalExpression(expr) ?: return "Error"
        return formatNumber(evaluated)
    }

    fun formatDisplayExpr(expr: String): String {
        if (expr.isEmpty()) return ""
        return expr
            .replace("*", "×")
            .replace("/", "÷")
            .replace("-", "−")
    }

    internal fun evalExpression(expr: String): BigDecimal? {
        val tokens = tokenize(expr) ?: return null
        if (tokens.isEmpty()) return null

        // First pass: * and /
        val reduced = mutableListOf<Any>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            if (t == "*" || t == "/") {
                val left = reduced.removeAt(reduced.lastIndex) as? BigDecimal ?: return null
                val right = tokens.getOrNull(i + 1) as? BigDecimal ?: return null
                val res = if (t == "*") {
                    left.multiply(right, MC)
                } else {
                    if (right.compareTo(BigDecimal.ZERO) == 0) return null
                    left.divide(right, MC)
                }
                reduced.add(res)
                i += 2
            } else {
                reduced.add(t)
                i++
            }
        }

        // Second pass: + and -
        var acc = reduced.firstOrNull() as? BigDecimal ?: return null
        var j = 1
        while (j < reduced.size) {
            val op = reduced[j] as? String ?: return null
            val rhs = reduced.getOrNull(j + 1) as? BigDecimal ?: return null
            acc = if (op == "+") acc.add(rhs, MC) else acc.subtract(rhs, MC)
            j += 2
        }
        return acc
    }

    private fun tokenize(expr: String): List<Any>? {
        val out = mutableListOf<Any>()
        val sb = StringBuilder()
        for (idx in expr.indices) {
            val c = expr[idx]
            val isUnaryMinus = c == '-' && (idx == 0 || expr[idx - 1] in OPS)
            if (c.isDigit() || c == '.' || isUnaryMinus) {
                sb.append(c)
            } else if (c in OPS) {
                if (sb.isEmpty()) return null
                out.add(sb.toString().toBigDecimalOrNull() ?: return null)
                sb.clear()
                out.add(c.toString())
            } else {
                return null
            }
        }
        if (sb.isNotEmpty()) {
            out.add(sb.toString().toBigDecimalOrNull() ?: return null)
        }
        return out
    }

    private fun currentNumberToken(expr: String): String {
        val idx = expr.indexOfLast { it in OPS }
        return if (idx == -1) expr else expr.substring(idx + 1)
    }

    private fun formatNumber(value: BigDecimal): String {
        val normalized = if (value.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.ZERO
        } else {
            value.stripTrailingZeros()
        }
        val plain = normalized.toPlainString()
        return if (plain.length > 14) normalized.round(MathContext(10, RoundingMode.HALF_UP)).toString() else plain
    }

    private val DIGITS = setOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9")
    private val OPS = setOf('+', '-', '*', '/')
}
