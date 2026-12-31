package com.example.data

import java.net.URI
import java.time.ZonedDateTime

/** Deterministic trigger evaluator. It selects eligible flows; side effects are handled by the app host. */
object ProjectFlowRuntime {
    private val claimedManualRequestIds = LinkedHashSet<String>()
    private val claimedScheduledOccurrences = LinkedHashSet<String>()

    /** Claim each scheduled flow occurrence once across wallpaper Engines. */
    @Synchronized
    fun claimScheduledOccurrence(flowId: String, occurrenceKey: String): Boolean {
        if (flowId.isBlank() || occurrenceKey.isBlank()) return false
        val key = flowId + "|" + occurrenceKey
        if (!claimedScheduledOccurrences.add(key)) return false
        if (claimedScheduledOccurrences.size > 256) {
            val oldest = claimedScheduledOccurrences.iterator()
            if (oldest.hasNext()) { oldest.next(); oldest.remove() }
        }
        return true
    }

    fun scheduledOccurrenceKey(flow: ProjectFlow, lastTriggeredAtMs: Long?, now: ZonedDateTime): String? {
        return when (flow.trigger) {
            FlowTriggerType.INTERVAL -> {
                val interval = flow.triggerValue.toLongOrNull()?.takeIf { it >= 1_000L } ?: return null
                if (lastTriggeredAtMs == null) "interval:first" else {
                    if (lastTriggeredAtMs > Long.MAX_VALUE - interval) return null
                    "interval:" + (lastTriggeredAtMs + interval)
                }
            }
            FlowTriggerType.CRON -> "cron:" + (now.toInstant().toEpochMilli() / 60_000L)
            else -> null
        }
    }

    /**
     * A live wallpaper may have more than one Engine listening to the same
     * preferences (for example, preview and active wallpaper). Claim each
     * editor-issued request once per app process so only one Engine executes it.
     */
    @Synchronized
    fun claimManualRequest(requestId: String): Boolean {
        if (requestId.isBlank() || !claimedManualRequestIds.add(requestId)) return false
        if (claimedManualRequestIds.size > 128) {
            val oldest = claimedManualRequestIds.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            }
        }
        return true
    }

    data class Event(
        val manual: Boolean = false,
        val touchedLayerId: String? = null,
        val now: ZonedDateTime = ZonedDateTime.now(),
        val lastTriggeredAtMs: Map<String, Long> = emptyMap(),
        val globals: Map<String, Double> = emptyMap()
    )

    fun matchingFlows(flows: List<ProjectFlow>, event: Event): List<ProjectFlow> =
        flows.filter { flow ->
            flow.enabled && when (flow.trigger) {
                FlowTriggerType.MANUAL -> event.manual
                FlowTriggerType.TOUCH -> {
                    val touched = event.touchedLayerId ?: return@filter false
                    flow.triggerValue == "*" || flow.triggerValue == touched
                }
                FlowTriggerType.INTERVAL -> {
                    val interval = flow.triggerValue.toLongOrNull()?.takeIf { it >= 1_000L }
                        ?: return@filter false
                    val previous = event.lastTriggeredAtMs[flow.id] ?: return@filter true
                    val nowMs = event.now.toInstant().toEpochMilli()
                    previous <= Long.MAX_VALUE - interval && nowMs >= previous + interval
                }
                FlowTriggerType.CRON -> matchesCron(flow.triggerValue, event.now)
                FlowTriggerType.FORMULA -> ProjectRuntime.evaluateCondition(flow.triggerValue, event.globals) == true
            }
        }

    fun matchingScheduledFlows(flows: List<ProjectFlow>, event: Event): List<ProjectFlow> =
        matchingFlows(flows, event).filter { flow ->
            when (flow.trigger) {
                FlowTriggerType.INTERVAL -> true
                FlowTriggerType.CRON -> {
                    val previous = event.lastTriggeredAtMs[flow.id] ?: return@filter true
                    val nowMs = event.now.toInstant().toEpochMilli()
                    nowMs > previous && previous / 60_000L != nowMs / 60_000L
                }
                else -> false
            }
        }

    /** Validates a complete flow before it is saved or exposed as executable. */
    fun validateFlow(flow: ProjectFlow): Boolean {
        if (flow.id.isBlank() || flow.name.isBlank() || !validateActions(flow.actions)) return false
        return when (flow.trigger) {
            FlowTriggerType.MANUAL -> true
            FlowTriggerType.TOUCH -> flow.triggerValue == "*" ||
                flow.triggerValue.matches(Regex("[A-Za-z0-9_.:-]{1,128}"))
            FlowTriggerType.INTERVAL -> flow.triggerValue.toLongOrNull()?.let { it >= 1_000L } == true
            FlowTriggerType.CRON -> isValidCron(flow.triggerValue)
            FlowTriggerType.FORMULA -> flow.triggerValue.isNotBlank() && flow.triggerValue.length <= 256
        }
    }

    fun validateFlows(flows: List<ProjectFlow>): Boolean =
        flows.map { it.id }.distinct().size == flows.size && flows.all(::validateFlow)

    /** Checks cron syntax independently of the current date/time. */
    fun isValidCron(expression: String): Boolean {
        val fields = expression.trim().split(Regex("\\s+"))
        if (fields.size != 5) return false
        val limits = listOf(0..59, 0..23, 1..31, 1..12, 0..7)
        return fields.indices.all { index ->
            val field = fields[index]
            if (field.isBlank()) return@all false
            field.split(',').all { token ->
                if (token.isBlank()) return@all false
                val pieces = token.split('/')
                if (pieces.size > 2) return@all false
                val step = if (pieces.size == 2) pieces[1].toIntOrNull() else 1
                if (step == null || step <= 0) return@all false
                val base = pieces[0]
                when {
                    base == "*" -> true
                    base.contains('-') -> {
                        val ends = base.split('-')
                        if (ends.size != 2) false else {
                            val start = ends[0].toIntOrNull()
                            val end = ends[1].toIntOrNull()
                            start != null && end != null && start in limits[index] &&
                                end in limits[index] && start <= end
                        }
                    }
                    else -> base.toIntOrNull()?.let { it in limits[index] } == true
                }
            }
        }
    }

    /** Validates all payloads before an app-side executor can perform any side effects. */
    fun validateActions(actions: List<ProjectFlowAction>): Boolean {
        if (actions.map { it.id }.distinct().size != actions.size) return false
        return actions.all { action ->
            if (action.id.isBlank() || action.delayMs < 0L) return@all false
            when (action.type) {
                FlowActionType.SET_GLOBAL ->
                    action.target.matches(Regex("[A-Za-z_][A-Za-z0-9_]{0,63}"))
                FlowActionType.INCREMENT_GLOBAL ->
                    action.target.matches(Regex("[A-Za-z_][A-Za-z0-9_]{0,63}")) &&
                        action.value.toDoubleOrNull()?.isFinite() == true
                FlowActionType.DELAY -> action.delayMs in 0L..300_000L
                FlowActionType.HTTP_GET, FlowActionType.RSS_GET, FlowActionType.XML_XPATH -> {
                    val validTarget = action.target.matches(Regex("[A-Za-z_][A-Za-z0-9_]{0,63}"))
                    val validUrl = runCatching {
                        val uri = URI(action.value)
                        uri.scheme.equals("https", ignoreCase = true) &&
                            !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null
                    }.getOrDefault(false)
                    val validSelector = action.type != FlowActionType.XML_XPATH ||
                        (action.selector.isNotBlank() && action.selector.length <= 512)
                    validTarget && validUrl && validSelector
                }
                FlowActionType.SET_LAYER_VISIBILITY ->
                    action.target.isNotBlank() && action.target.length <= 128 &&
                        action.value.lowercase() in setOf("true", "false")
                FlowActionType.START_ANIMATION ->
                    action.target.isNotBlank() && action.target.length <= 128
            }
        }
    }

    /** Five-field cron matcher: minute hour day-of-month month day-of-week; uses supplied timezone. */
    fun matchesCron(expression: String, time: ZonedDateTime): Boolean {
        val fields = expression.trim().split(Regex("\\s+"))
        if (fields.size != 5) return false
        val values = listOf(time.minute, time.hour, time.dayOfMonth, time.monthValue, time.dayOfWeek.value % 7)
        val limits = listOf(0..59, 0..23, 1..31, 1..12, 0..7)
        return fields.indices.all { index -> matchesCronField(fields[index], values[index], limits[index]) }
    }

    private fun matchesCronField(field: String, value: Int, range: IntRange): Boolean {
        if (field.isBlank()) return false
        val tokens = field.split(',')
        if (tokens.any { it.isBlank() }) return false
        val parsed = tokens.map { token ->
            val pieces = token.split('/')
            if (pieces.size > 2) return false
            val step = if (pieces.size == 2) pieces[1].toIntOrNull() else 1
            if (step == null || step <= 0) return false
            val base = pieces[0]
            val bounds = when {
                base == "*" -> range.first..range.last
                base.contains('-') -> {
                    val ends = base.split('-')
                    if (ends.size != 2) return false
                    val start = ends[0].toIntOrNull() ?: return false
                    val end = ends[1].toIntOrNull() ?: return false
                    if (start !in range || end !in range || start > end) return false
                    start..end
                }
                else -> {
                    val number = base.toIntOrNull() ?: return false
                    if (number !in range) return false
                    if (range.first == 0 && range.last == 7 && number == 7) 0..0
                    else if (pieces.size == 2) number..range.last else number..number
                }
            }
            bounds to step
        }
        return parsed.any { (bounds, step) -> value in bounds && (value - bounds.first) % step == 0 }
    }
}
