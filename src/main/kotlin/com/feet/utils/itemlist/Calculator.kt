package com.feet.utils.itemlist

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Math in the Item List search bar: `+ - * / % ^`, parentheses, decimals, `k` / `m` / `b` suffixes (1e3 / 1e6 / 1e9).
 * Text counts as math only if it parses fully and has at least one binary operator (so `50` or `-hyperion` stay searches).
 */
object Calculator {
    private val format = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))
    private val plain = DecimalFormat("0.##", DecimalFormatSymbols(Locale.US))

    fun evaluate(text: String): Double? {
        val p = Parser(text.lowercase())
        val value = runCatching { p.expr() }.getOrNull() ?: return null
        p.skipSpaces()
        if (p.pos != p.s.length || p.ops == 0 || !value.isFinite()) return null
        return value
    }

    fun format(value: Double): String = format.format(value)
    fun plain(value: Double): String = plain.format(value)

    private class Parser(val s: String) {
        var pos = 0
        var ops = 0

        fun skipSpaces() { while (pos < s.length && s[pos] == ' ') pos++ }

        private fun eat(c: Char): Boolean {
            skipSpaces()
            if (pos < s.length && s[pos] == c) { pos++; return true }
            return false
        }

        fun expr(): Double {
            var v = term()
            while (true) {
                v = when {
                    eat('+') -> { ops++; v + term() }
                    eat('-') -> { ops++; v - term() }
                    else -> return v
                }
            }
        }

        private fun term(): Double {
            var v = unary()
            while (true) {
                v = when {
                    eat('*') -> { ops++; v * unary() }
                    eat('/') -> { ops++; v / unary() }
                    eat('%') -> { ops++; v % unary() }
                    else -> return v
                }
            }
        }

        private fun unary(): Double = when {
            eat('-') -> -unary()
            eat('+') -> unary()
            else -> power()
        }

        private fun power(): Double {
            val base = primary()
            if (eat('^')) { ops++; return Math.pow(base, unary()) }
            return base
        }

        private fun primary(): Double {
            if (eat('(')) {
                val v = expr()
                if (!eat(')')) error("missing )")
                return v
            }
            skipSpaces()
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' || s[pos] == ',')) pos++
            val num = s.substring(start, pos).replace(",", "").toDoubleOrNull() ?: error("number expected")
            val mult = when (s.getOrNull(pos)) {
                'k' -> 1e3
                'm' -> 1e6
                'b' -> 1e9
                else -> return num
            }
            pos++
            return num * mult
        }
    }
}
