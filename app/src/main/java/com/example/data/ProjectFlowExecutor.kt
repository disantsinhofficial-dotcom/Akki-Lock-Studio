package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * App-side boundary for the side effects a project flow is allowed to perform.
 * Implementations own persistence and UI/wallpaper synchronization.
 */
interface ProjectFlowActionHost {
    suspend fun readGlobal(name: String): String?
    suspend fun writeGlobal(name: String, value: String)
    suspend fun setLayerVisibility(layerId: String, visible: Boolean)
    suspend fun startAnimation(layerId: String)
}

/** Executes local flow actions in authored order. Network actions are intentionally excluded. */
class ProjectFlowExecutor(
    private val host: ProjectFlowActionHost,
    private val wait: suspend (Long) -> Unit = { delay(it) }
) {
    data class Report(
        val completedActionIds: List<String>,
        val failedActionId: String? = null,
        val error: String? = null
    ) {
        val succeeded: Boolean get() = failedActionId == null && error == null
    }

    suspend fun execute(flow: ProjectFlow): Report {
        if (!flow.enabled) return Report(emptyList(), error = "Flow is disabled")
        if (!ProjectFlowRuntime.validateActions(flow.actions)) {
            return Report(emptyList(), error = "Flow contains invalid actions")
        }
        if (flow.actions.any { it.type == FlowActionType.HTTP_GET }) {
            return Report(emptyList(), error = "HTTP_GET is not supported by the local action executor")
        }

        val completed = mutableListOf<String>()
        for (action in flow.actions) {
            try {
                when (action.type) {
                    FlowActionType.SET_GLOBAL -> host.writeGlobal(action.target, action.value)
                    FlowActionType.INCREMENT_GLOBAL -> {
                        val increment = action.value.toDoubleOrNull()?.takeIf { it.isFinite() }
                            ?: error("Increment value must be finite")
                        val current = host.readGlobal(action.target)?.toDoubleOrNull()
                            ?.takeIf { it.isFinite() }
                            ?: error("Global '${action.target}' is missing or not numeric")
                        val updated = current + increment
                        require(updated.isFinite()) { "Global increment overflowed" }
                        host.writeGlobal(action.target, updated.toString())
                    }
                    FlowActionType.DELAY -> if (action.delayMs > 0L) wait(action.delayMs)
                    FlowActionType.SET_LAYER_VISIBILITY ->
                        host.setLayerVisibility(action.target, action.value.toBooleanStrict())
                    FlowActionType.START_ANIMATION -> host.startAnimation(action.target)
                    FlowActionType.HTTP_GET -> error("HTTP_GET is not supported by the local action executor")
                }
                completed += action.id
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                return Report(
                    completedActionIds = completed.toList(),
                    failedActionId = action.id,
                    error = failure.message ?: "Action failed"
                )
            }
        }
        return Report(completedActionIds = completed.toList())
    }
}
