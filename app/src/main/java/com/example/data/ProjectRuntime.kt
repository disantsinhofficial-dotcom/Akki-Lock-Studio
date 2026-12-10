package com.example.data

import kotlin.math.pow

/** Small deterministic runtime for project globals, numeric formulas and keyframe tracks. */
object ProjectRuntime {
    /** Converts elapsed wall-clock time into GIF timeline time at a bounded playback rate. */
    fun gifFrameTimeMs(elapsedMs: Long, playbackSpeed: Float): Long =
        (elapsedMs.coerceAtLeast(0L).toDouble() * playbackSpeed.coerceIn(0.25f, 3f).toDouble()).toLong()

    /** Evaluates a boolean expression with comparisons, NOT, AND and OR. Returns null for invalid input. */
    fun evaluateCondition(expression: String, globals: Map<String, Double>): Boolean? =
        runCatching { conditionValue(expression.trim(), globals) }.getOrNull()

    /** Evaluates one of two numeric formulas after checking a boolean condition. */
    /** Blank or invalid conditions fail open so a typo never makes content disappear. */
    fun isVisible(visibilityFormula: String, globals: Map<String, Double>): Boolean =
        visibilityFormula.isBlank() || evaluateCondition(visibilityFormula, globals) != false

    fun evaluateConditional(
        condition: String,
        whenTrue: String,
        whenFalse: String,
        globals: Map<String, Double>
    ): Double? {
        val accepted = evaluateCondition(condition, globals) ?: return null
        return evaluateFormula(if (accepted) whenTrue else whenFalse, globals)
    }

    private fun conditionValue(source: String, globals: Map<String, Double>): Boolean {
        val input = stripOuterParentheses(source.trim())
        require(input.isNotEmpty()) { "Empty condition" }

        splitLogical(input, "OR").takeIf { it.size > 1 }?.let { parts ->
            return parts.any { conditionValue(it, globals) }
        }
        splitLogical(input, "AND").takeIf { it.size > 1 }?.let { parts ->
            return parts.all { conditionValue(it, globals) }
        }
        if (input.startsWith("NOT ", ignoreCase = true)) {
            return !conditionValue(input.substring(4), globals)
        }
        if (input.startsWith("!")) return !conditionValue(input.substring(1), globals)

        val comparison = findComparison(input)
        if (comparison != null) {
            val left = evaluateFormula(input.substring(0, comparison.first), globals)
                ?: error("Invalid left comparison value")
            val right = evaluateFormula(input.substring(comparison.first + comparison.second.length), globals)
                ?: error("Invalid right comparison value")
            return when (comparison.second) {
                ">=" -> left >= right
                "<=" -> left <= right
                "==" -> left == right
                "!=" -> left != right
                ">" -> left > right
                "<" -> left < right
                else -> error("Unsupported comparison")
            }
        }
        return when (input.lowercase()) {
            "true" -> true
            "false" -> false
            else -> (evaluateFormula(input, globals) ?: error("Invalid condition")) != 0.0
        }
    }

    private fun splitLogical(source: String, operator: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        var index = 0
        while (index <= source.length - operator.length) {
            when (source[index]) {
                '(' -> depth++
                ')' -> depth--
            }
            if (depth == 0 && source.regionMatches(index, operator, 0, operator.length, ignoreCase = true)) {
                val before = source.getOrNull(index - 1)
                val after = source.getOrNull(index + operator.length)
                val leftBoundary = before == null || before.isWhitespace() || before == ')'
                val rightBoundary = after == null || after.isWhitespace() || after == '('
                if (leftBoundary && rightBoundary) {
                    parts += source.substring(start, index).trim()
                    index += operator.length
                    start = index
                    continue
                }
            }
            index++
        }
        if (parts.isEmpty()) return listOf(source)
        parts += source.substring(start).trim()
        require(parts.all { it.isNotEmpty() }) { "Incomplete logical expression" }
        return parts
    }

    private fun findComparison(source: String): Pair<Int, String>? {
        var depth = 0
        var index = 0
        while (index < source.length) {
            when (source[index]) {
                '(' -> depth++
                ')' -> depth--
            }
            if (depth == 0) {
                val operator = listOf(">=", "<=", "==", "!=", ">", "<")
                    .firstOrNull { source.startsWith(it, index) }
                if (operator != null) return index to operator
            }
            index++
        }
        return null
    }

    private fun stripOuterParentheses(source: String): String {
        var value = source
        while (value.startsWith("(") && value.endsWith(")")) {
            var depth = 0
            var enclosesAll = true
            value.forEachIndexed { index, char ->
                if (char == '(') depth++
                if (char == ')') depth--
                if (depth == 0 && index != value.lastIndex) enclosesAll = false
            }
            if (!enclosesAll || depth != 0) break
            value = value.substring(1, value.length - 1).trim()
        }
        return value
    }

    /** Repeat count means additional cycles after the first play; zero means infinite when looping. */
    fun shouldStopAnimation(loopEnabled: Boolean, repeatCount: Int, completedCycles: Int): Boolean =
        !loopEnabled || (repeatCount > 0 && completedCycles > repeatCount.coerceAtLeast(0))

    fun evaluateFormula(expression: String, globals: Map<String, Double>): Double? =
        runCatching { FormulaParser(expression, globals).parse().also { require(it.isFinite()) } }.getOrNull()

    /** Resolves {{numeric expression}} and ${globalName} tokens without executing arbitrary code. */
    fun resolveDynamicText(template: String, formula: String, globals: Map<String, Double>): String {
        if (formula.isNotBlank()) {
            val value = evaluateFormula(formula, globals) ?: return template
            return if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
        }
        val expressionPattern = Regex("\\{\\{([^{}]+)}}")
        val withExpressions = expressionPattern.replace(template) { match ->
            val value = evaluateFormula(match.groupValues[1], globals)
            value?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }
                ?: match.value
        }
        val globalPattern = Regex("\\$\\{([A-Za-z_][A-Za-z0-9_]*)}")
        return globalPattern.replace(withExpressions) { match ->
            val value = globals[match.groupValues[1]] ?: return@replace match.value
            if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
        }
    }

    /** Evaluates ordered color rules. Invalid/unmatched rules return null to preserve the base color. */
    fun evaluateColorRules(rules: String, globals: Map<String, Double>): String? {
        if (rules.isBlank()) return null
        val entries = rules.split(';').map { it.trim() }.filter { it.isNotEmpty() }
        var fallback: String? = null
        for (entry in entries) {
            val separator = entry.indexOf("=>")
            if (separator <= 0) return null
            val condition = entry.substring(0, separator).trim()
            val color = entry.substring(separator + 2).trim()
            if (!color.matches(Regex("#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})"))) return null
            if (condition.equals("default", ignoreCase = true)) {
                fallback = color
            } else if (evaluateCondition(condition, globals) == true) {
                return color
            } else if (evaluateCondition(condition, globals) == null) {
                return null
            }
        }
        return fallback
    }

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

    /** Maps elapsed time onto a finite or repeating animation timeline. repeatCount is additional cycles. */
    fun animationTimeMs(
        elapsedMs: Long,
        durationMs: Long,
        loopEnabled: Boolean,
        repeatCount: Int,
        autoReverse: Boolean
    ): Long {
        val duration = durationMs.coerceAtLeast(1L)
        val elapsed = elapsedMs.coerceAtLeast(0L)
        val repeats = repeatCount.coerceAtLeast(0)
        val infinite = loopEnabled && repeats == 0
        // Repeat count is only meaningful when looping is enabled.
        val cycles = when {
            infinite -> Long.MAX_VALUE
            loopEnabled -> repeats.toLong() + 1L
            else -> 1L
        }
        val cycleIndex = if (infinite) elapsed / duration else (elapsed / duration).coerceAtMost(cycles - 1L)
        val totalDuration = if (infinite || cycles > Long.MAX_VALUE / duration) Long.MAX_VALUE else cycles * duration
        val finished = !infinite && elapsed >= totalDuration
        val withinCycle = if (finished) duration else elapsed % duration
        val reverse = autoReverse && (if (finished) cycles - 1L else cycleIndex) % 2L == 1L
        return if (reverse) duration - withinCycle else withinCycle
    }

    fun isAnimationActive(
        elapsedMs: Long,
        durationMs: Long,
        loopEnabled: Boolean,
        repeatCount: Int
    ): Boolean {
        if (loopEnabled && repeatCount <= 0) return true
        val duration = durationMs.coerceAtLeast(1L)
        val cycles = if (loopEnabled) repeatCount.coerceAtLeast(0).toLong() + 1L else 1L
        val total = if (cycles > Long.MAX_VALUE / duration) Long.MAX_VALUE else cycles * duration
        return elapsedMs.coerceAtLeast(0L) < total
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
            return value.also { require(it.isFinite()) }
        }

        private fun expression(): Double {
            var value = term()
            while (true) {
                whitespace()
                value = when (peek()) {
                    '+' -> { index++; checked(value + term()) }
                    '-' -> { index++; checked(value - term()) }
                    else -> return value
                }
            }
        }

        private fun term(): Double {
            var value = power()
            while (true) {
                whitespace()
                value = when (peek()) {
                    '*' -> { index++; checked(value * power()) }
                    '/' -> { index++; val divisor = power(); require(divisor != 0.0); checked(value / divisor) }
                    '%' -> { index++; val divisor = power(); require(divisor != 0.0); checked(value % divisor) }
                    else -> return value
                }
            }
        }

        private fun power(): Double {
            val base = unary()
            whitespace()
            return if (peek() == '^') {
                index++
                checked(base.pow(power()))
            } else base
        }

        private fun unary(): Double {
            whitespace()
            return when (peek()) {
                '+' -> { index++; unary() }
                '-' -> { index++; checked(-unary()) }
                else -> atom()
            }
        }

        private fun atom(): Double {
            whitespace()
            if (peek() == '(') {
                index++
                val value = expression()
                whitespace()
                require(peek() == ')') { "Missing closing parenthesis" }
                index++
                return value
            }
            if (peek()?.isDigit() == true || peek() == '.') return number()
            val name = identifier()
            whitespace()
            if (peek() == '(') return function(name)
            return when (name.lowercase()) {
                "pi" -> Math.PI
                "e" -> Math.E
                else -> globals[name] ?: error("Unknown global: $name")
            }
        }

        private fun number(): Double {
            val start = index
            var hasDigit = false
            while (peek()?.isDigit() == true) { index++; hasDigit = true }
            if (peek() == '.') {
                index++
                while (peek()?.isDigit() == true) { index++; hasDigit = true }
            }
            require(hasDigit) { "Invalid number" }
            if (peek() == 'e' || peek() == 'E') {
                index++
                if (peek() == '+' || peek() == '-') index++
                val exponentStart = index
                while (peek()?.isDigit() == true) index++
                require(index > exponentStart) { "Invalid exponent" }
            }
            return source.substring(start, index).toDouble().also { require(it.isFinite()) }
        }

        private fun identifier(): String {
            val start = index
            require(peek()?.isLetter() == true || peek() == '_') { "Expected number, global, or function" }
            index++
            while (peek()?.isLetterOrDigit() == true || peek() == '_') index++
            return source.substring(start, index)
        }

        private fun function(name: String): Double {
            require(peek() == '(')
            index++
            val args = mutableListOf<Double>()
            whitespace()
            if (peek() != ')') {
                while (true) {
                    args += expression()
                    whitespace()
                    if (peek() != ',') break
                    index++
                }
            }
            require(peek() == ')') { "Missing function closing parenthesis" }
            index++
            val lower = name.lowercase()
            val result = when (lower) {
                "abs" -> { require(args.size == 1); kotlin.math.abs(args[0]) }
                "sqrt" -> { require(args.size == 1 && args[0] >= 0.0); kotlin.math.sqrt(args[0]) }
                "floor" -> { require(args.size == 1); kotlin.math.floor(args[0]) }
                "ceil" -> { require(args.size == 1); kotlin.math.ceil(args[0]) }
                "round" -> { require(args.size == 1); kotlin.math.round(args[0]) }
                "sin" -> { require(args.size == 1); kotlin.math.sin(args[0]) }
                "cos" -> { require(args.size == 1); kotlin.math.cos(args[0]) }
                "tan" -> { require(args.size == 1); kotlin.math.tan(args[0]) }
                "log" -> { require(args.size == 1 && args[0] > 0.0); kotlin.math.log10(args[0]) }
                "ln" -> { require(args.size == 1 && args[0] > 0.0); kotlin.math.ln(args[0]) }
                "min" -> { require(args.size >= 2); args.minOrNull()!! }
                "max" -> { require(args.size >= 2); args.maxOrNull()!! }
                "pow" -> { require(args.size == 2); args[0].pow(args[1]) }
                "clamp" -> { require(args.size == 3 && args[1] <= args[2]); args[0].coerceIn(args[1], args[2]) }
                else -> error("Unsupported function: $name")
            }
            return checked(result)
        }

        private fun checked(value: Double): Double = value.also { require(it.isFinite()) }
        private fun peek(): Char? = source.getOrNull(index)
        private fun whitespace() { while (index < source.length && source[index].isWhitespace()) index++ }
    }
}
