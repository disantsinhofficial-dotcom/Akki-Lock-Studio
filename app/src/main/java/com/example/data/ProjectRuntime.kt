package com.example.data

import kotlin.math.pow

/** Small deterministic runtime for project globals, numeric formulas and keyframe tracks. */
object ProjectRuntime {
    /** Repeat count means additional cycles after the first play; zero means infinite when looping. */
    fun shouldStopAnimation(loopEnabled: Boolean, repeatCount: Int, completedCycles: Int): Boolean =
        !loopEnabled || (repeatCount > 0 && completedCycles > repeatCount.coerceAtLeast(0))

    fun evaluateFormula(expression: String, globals: Map<String, Double>): Double? =
        runCatching { FormulaParser(expression, globals).parse().also { require(it.isFinite()) } }.getOrNull()

    /** Resolves formula-backed globals and rejects cyclic dependencies. */
    fun resolveGlobals(globals: Map<String, Pair<String, String>>): Map<String, Double> {
        val resolved = linkedMapOf<String, Double>()
        val visiting = mutableSetOf<String>()
        fun resolve(name: String): Double? {
            resolved[name]?.let { return it }
            val entry = globals[name] ?: return null
            if (!visiting.add(name)) return null
            val result = if (entry.second.isNotBlank()) {
                val dependencies = globals.keys.mapNotNull { key ->
                    if (key == name && key in visiting) null else resolve(key)?.let { key to it }
                }.toMap()
                evaluateFormula(entry.second, dependencies)
            } else entry.first.toDoubleOrNull()?.takeIf { it.isFinite() }
            visiting.remove(name)
            if (result != null) resolved[name] = result
            return result
        }
        globals.keys.forEach(::resolve)
        return resolved
    }

    /** True when at least one usable keyframe track can change the rendered frame. */
    fun hasKeyframeTracks(frames: List<AnimationKeyframe>): Boolean = frames.any {
        it.property.isNotBlank() && it.timeMs >= 0L && it.value.isFinite()
    }

    fun keyframeValue(frames: List<AnimationKeyframe>, property: String, timeMs: Long): Float? {
        val track = frames.asSequence()
            .filter { it.property.equals(property, true) && it.timeMs >= 0L && it.value.isFinite() }
            .sortedBy { it.timeMs }
            .distinctBy { it.timeMs }
            .toList()
        if (track.isEmpty()) return null
        if (timeMs <= track.first().timeMs) return track.first().value
        if (timeMs >= track.last().timeMs) return track.last().value
        val rightIndex = track.indexOfFirst { it.timeMs >= timeMs }
        val left = track[rightIndex - 1]
        val right = track[rightIndex]
        val span = (right.timeMs - left.timeMs).coerceAtLeast(1L)
        var t = (timeMs - left.timeMs).toFloat() / span.toFloat()
        t = applyEasing(t, right.easing, right.bezierX1, right.bezierY1, right.bezierX2, right.bezierY2)
        return left.value + (right.value - left.value) * t
    }

    /** Applies a cubic Bezier by solving x before sampling y. */
    fun applyEasing(progress: Float, easing: String, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        if (!easing.equals("CUBIC_BEZIER", true)) return applyEasing(progress, easing)
        val targetX = progress.coerceIn(0f, 1f)
        val p1x = x1.coerceIn(0f, 1f)
        val p2x = x2.coerceIn(0f, 1f)
        val p1y = y1.coerceIn(-2f, 2f)
        val p2y = y2.coerceIn(-2f, 2f)
        fun component(t: Float, a: Float, b: Float): Float {
            val inverse = 1f - t
            return 3f * inverse * inverse * t * a + 3f * inverse * t * t * b + t * t * t
        }
        var low = 0f
        var high = 1f
        repeat(24) {
            val mid = (low + high) / 2f
            if (component(mid, p1x, p2x) < targetX) low = mid else high = mid
        }
        return component((low + high) / 2f, p1y, p2y)
    }
    /** Samples an easing curve for graph visualization using normalized input positions. */
    fun easingSamples(
        easing: String,
        sampleCount: Int = 41,
        x1: Float = 0.25f,
        y1: Float = 0.1f,
        x2: Float = 0.25f,
        y2: Float = 1f
    ): List<Pair<Float, Float>> {
        val count = sampleCount.coerceIn(2, 501)
        return (0 until count).map { index ->
            val x = index.toFloat() / (count - 1).toFloat()
            val y = if (easing.equals("CUBIC_BEZIER", true)) applyEasing(x, easing, x1, y1, x2, y2) else applyEasing(x, easing)
            x to y
        }
    }

    /** Deterministic easing curves shared by editor preview and wallpaper rendering. */
    fun applyEasing(progress: Float, easing: String): Float {
        val t = progress.coerceIn(0f, 1f)
        return when (easing.uppercase()) {
            "EASE_IN" -> t * t
            "EASE_OUT" -> 1f - (1f - t) * (1f - t)
            "EASE_IN_OUT" -> if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).let { it * it } / 2f
            "CUBIC_BEZIER" -> applyEasing(t, "CUBIC_BEZIER", 0.25f, 0.1f, 0.25f, 1f)
            "BOUNCE" -> {
                val n = 7.5625f
                val d = 2.75f
                when {
                    t < 1f / d -> n * t * t
                    t < 2f / d -> { val x = t - 1.5f / d; n * x * x + 0.75f }
                    t < 2.5f / d -> { val x = t - 2.25f / d; n * x * x + 0.9375f }
                    else -> { val x = t - 2.625f / d; n * x * x + 0.984375f }
                }
            }
            "ELASTIC" -> if (t == 0f || t == 1f) t else
                (-(2.0.pow(10.0 * t - 10.0) * kotlin.math.sin((t * 10.0 - 10.75) * (2.0 * Math.PI / 3.0)))).toFloat()
                    .coerceIn(-0.08f, 1.08f)
            else -> t
        }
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
                    '+' -> { index++; (value + term()).also { require(it.isFinite()) } }
                    '-' -> { index++; (value - term()).also { require(it.isFinite()) } }
                    else -> return value
                }
            }
        }
        private fun term(): Double {
            var value = atom()
            while (true) {
                whitespace()
                value = when (peek()) {
                    '*' -> { index++; (value * atom()).also { require(it.isFinite()) } }
                    '/' -> { index++; val divisor = atom(); require(divisor != 0.0); (value / divisor).also { require(it.isFinite()) } }
                    '%' -> { index++; val divisor = atom(); require(divisor != 0.0); (value % divisor).also { require(it.isFinite()) } }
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
