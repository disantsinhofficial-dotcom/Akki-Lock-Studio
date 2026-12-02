package com.example.data

/** Small deterministic runtime for project globals, numeric formulas and keyframe tracks. */
object ProjectRuntime {
    fun evaluateFormula(expression: String, globals: Map<String, Double>): Double? =
        runCatching { FormulaParser(expression, globals).parse() }.getOrNull()

    fun keyframeValue(frames: List<AnimationKeyframe>, property: String, timeMs: Long): Float? {
        val track = frames.filter { it.property.equals(property, true) }.sortedBy { it.timeMs }
        if (track.isEmpty()) return null
        if (timeMs <= track.first().timeMs) return track.first().value
        if (timeMs >= track.last().timeMs) return track.last().value
        val rightIndex = track.indexOfFirst { it.timeMs >= timeMs }
        val left = track[rightIndex - 1]
        val right = track[rightIndex]
        val span = (right.timeMs - left.timeMs).coerceAtLeast(1L)
        var t = (timeMs - left.timeMs).toFloat() / span.toFloat()
        t = when (right.easing.uppercase()) {
            "EASE_IN" -> t * t
            "EASE_OUT" -> 1f - (1f - t) * (1f - t)
            "EASE_IN_OUT" -> if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).let { it * it } / 2f
            else -> t
        }
        return left.value + (right.value - left.value) * t
    }

    private class FormulaParser(private val source: String, private val globals: Map<String, Double>) {
        private var index = 0
        fun parse(): Double {
            val value = expression()
            whitespace()
            require(index == source.length) { "Unexpected formula token" }
            return value
        }
        private fun expression(): Double {
            var value = term()
            while (true) {
                whitespace()
                value = when (peek()) {
                    '+' -> { index++; value + term() }
                    '-' -> { index++; value - term() }
                    else -> return value
                }
            }
        }
        private fun term(): Double {
            var value = atom()
            while (true) {
                whitespace()
                value = when (peek()) {
                    '*' -> { index++; value * atom() }
                    '/' -> { index++; value / atom() }
                    '%' -> { index++; value % atom() }
                    else -> return value
                }
            }
        }
        private fun atom(): Double {
            whitespace()
            if (peek() == '(') { index++; val v = expression(); whitespace(); require(peek() == ')'); index++; return v }
            if (peek() == '-') { index++; return -atom() }
            val start = index
            while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_' || source[index] == '.')) index++
            require(index > start) { "Expected number or global" }
            val token = source.substring(start, index)
            return token.toDoubleOrNull() ?: globals[token] ?: error("Unknown global: $token")
        }
        private fun peek(): Char? = source.getOrNull(index)
        private fun whitespace() { while (index < source.length && source[index].isWhitespace()) index++ }
    }
}
