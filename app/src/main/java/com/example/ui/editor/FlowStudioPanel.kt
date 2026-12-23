package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FlowActionType
import com.example.data.FlowTriggerType
import com.example.data.LayerModel
import com.example.data.ProjectFlow
import com.example.data.ProjectFlowAction
import com.example.data.ProjectFlowRuntime
import java.util.UUID

@Composable
fun FlowStudioPanel(
    flows: List<ProjectFlow>,
    layers: List<LayerModel>,
    onUpdateFlows: (List<ProjectFlow>) -> Unit,
    onRunFlow: (String) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().height(205.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("AUTOMATION FLOWS", color = Color.White, fontSize = 11.sp)
                Text("Configure triggers, Globals, HTTPS, RSS and XPath actions.", color = Color.LightGray, fontSize = 9.sp)
            }
            Button(onClick = {
                val id = UUID.randomUUID().toString()
                onUpdateFlows(flows + ProjectFlow(id, "New Flow"))
            }) { Text("Add flow") }
        }

        if (flows.isEmpty()) {
            Text("No flows yet. Add a flow to automate your lock screen.", color = Color.LightGray, fontSize = 10.sp)
        }

        flows.forEach { flow ->
            var triggerMenu by remember(flow.id) { mutableStateOf(false) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF202632))
            ) {
                Column(Modifier.fillMaxWidth().padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = flow.name,
                            onValueChange = { name -> onUpdateFlows(flows.map { if (it.id == flow.id) it.copy(name = name) else it }) },
                            label = { Text("Flow name") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Switch(
                            checked = flow.enabled,
                            onCheckedChange = { enabled -> onUpdateFlows(flows.map { if (it.id == flow.id) it.copy(enabled = enabled) else it }) }
                        )
                        TextButton(onClick = { onUpdateFlows(flows.filterNot { it.id == flow.id }) }) { Text("Delete") }
                    }
                    val valid = ProjectFlowRuntime.validateFlow(flow)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Trigger:", color = Color.White, fontSize = 10.sp)
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(onClick = { triggerMenu = true }) { Text(flow.trigger.name) }
                        DropdownMenu(expanded = triggerMenu, onDismissRequest = { triggerMenu = false }) {
                            FlowTriggerType.values().forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(type.name) },
                                    onClick = {
                                        val defaultValue = when (type) {
                                            FlowTriggerType.TOUCH -> "*"
                                            FlowTriggerType.INTERVAL -> "60000"
                                            FlowTriggerType.CRON -> "0 * * * *"
                                            FlowTriggerType.FORMULA -> "battery < 20"
                                            FlowTriggerType.MANUAL -> ""
                                        }
                                        onUpdateFlows(flows.map {
                                            if (it.id == flow.id) it.copy(trigger = type, triggerValue = defaultValue) else it
                                        })
                                        triggerMenu = false
                                    }
                                )
                            }
                        }
                        if (flow.trigger == FlowTriggerType.MANUAL) {
                            OutlinedButton(
                                onClick = { onRunFlow(flow.id) },
                                enabled = flow.enabled && valid
                            ) { Text("Run now") }
                        }
                    }
                    if (flow.trigger != FlowTriggerType.MANUAL) {
                        OutlinedTextField(
                            value = flow.triggerValue,
                            onValueChange = { value -> onUpdateFlows(flows.map { if (it.id == flow.id) it.copy(triggerValue = value) else it }) },
                            label = {
                                Text(when (flow.trigger) {
                                    FlowTriggerType.TOUCH -> "Layer ID or *"
                                    FlowTriggerType.INTERVAL -> "Interval milliseconds (min 1000)"
                                    FlowTriggerType.CRON -> "Cron: minute hour day month weekday"
                                    FlowTriggerType.FORMULA -> "Formula condition"
                                    FlowTriggerType.MANUAL -> "Trigger value"
                                })
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    }

                    flow.actions.forEach { action ->
                        var actionMenu by remember(flow.id, action.id) { mutableStateOf(false) }
                        Surface(color = Color(0xFF303844), shape = RoundedCornerShape(7.dp)) {
                            Column(Modifier.fillMaxWidth().padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(onClick = { actionMenu = true }) {
                                        Text(action.type.name.replace('_', ' '), fontSize = 9.sp)
                                    }
                                    DropdownMenu(expanded = actionMenu, onDismissRequest = { actionMenu = false }) {
                                        FlowActionType.values().forEach { type ->
                                            DropdownMenuItem(
                                                text = { Text(type.name.replace('_', ' ')) },
                                                onClick = {
                                                    val defaultTarget = if (type == FlowActionType.SET_LAYER_VISIBILITY || type == FlowActionType.START_ANIMATION) {
                                                        layers.firstOrNull()?.id.orEmpty()
                                                    } else "status"
                                                    val defaultValue = when (type) {
                                                        FlowActionType.SET_LAYER_VISIBILITY -> "true"
                                                        FlowActionType.INCREMENT_GLOBAL -> "1"
                                                        FlowActionType.DELAY -> ""
                                                        else -> action.value
                                                    }
                                                    onUpdateFlows(flows.map { current ->
                                                        if (current.id != flow.id) current else current.copy(actions = current.actions.map {
                                                            if (it.id == action.id) it.copy(type = type, target = defaultTarget, value = defaultValue) else it
                                                        })
                                                    })
                                                    actionMenu = false
                                                }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = {
                                        onUpdateFlows(flows.map { current ->
                                            if (current.id == flow.id) current.copy(actions = current.actions.filterNot { it.id == action.id }) else current
                                        })
                                    }) { Text("Remove") }
                                }
                                OutlinedTextField(
                                    value = action.target,
                                    onValueChange = { target -> updateAction(flows, flow, action) { it.copy(target = target) } .also(onUpdateFlows) },
                                    label = { Text(if (action.type == FlowActionType.SET_LAYER_VISIBILITY || action.type == FlowActionType.START_ANIMATION) "Layer ID" else "Global name") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )
                                when (action.type) {
                                    FlowActionType.DELAY -> OutlinedTextField(
                                        value = action.delayMs.toString(),
                                        onValueChange = { value -> updateAction(flows, flow, action) { it.copy(delayMs = value.toLongOrNull() ?: 0L) }.also(onUpdateFlows) },
                                        label = { Text("Delay milliseconds (max 300000)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                    FlowActionType.START_ANIMATION -> Unit
                                    else -> OutlinedTextField(
                                        value = action.value,
                                        onValueChange = { value -> updateAction(flows, flow, action) { it.copy(value = value) }.also(onUpdateFlows) },
                                        label = {
                                            Text(when (action.type) {
                                                FlowActionType.HTTP_GET -> "HTTPS URL"
                                                FlowActionType.RSS_GET -> "HTTPS RSS feed URL"
                                                FlowActionType.XML_XPATH -> "HTTPS XML URL"
                                                FlowActionType.SET_LAYER_VISIBILITY -> "Visible: true / false"
                                                FlowActionType.INCREMENT_GLOBAL -> "Increment amount"
                                                else -> "Value"
                                            })
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                                if (action.type == FlowActionType.XML_XPATH) {
                                    OutlinedTextField(
                                        value = action.selector,
                                        onValueChange = { selector -> updateAction(flows, flow, action) { it.copy(selector = selector) }.also(onUpdateFlows) },
                                        label = { Text("XPath expression") },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(onClick = {
                        val type = FlowActionType.SET_GLOBAL
                        val action = ProjectFlowAction(
                            id = UUID.randomUUID().toString(),
                            type = type,
                            target = "status",
                            value = "ready"
                        )
                        onUpdateFlows(flows.map { if (it.id == flow.id) it.copy(actions = it.actions + action) else it })
                    }) { Text("Add action") }

                    Text(
                        if (valid) "${flow.actions.size} actions · configuration valid"
                        else "Check trigger and action settings: layer ID, interval, cron, formula, target, HTTPS URL or XPath.",
                        color = if (valid) Color(0xFF80CBC4) else Color(0xFFFF8A80),
                        fontSize = 9.sp
                    )
                }
            }
        }
    }
}

private fun updateAction(
    flows: List<ProjectFlow>,
    flow: ProjectFlow,
    action: ProjectFlowAction,
    transform: (ProjectFlowAction) -> ProjectFlowAction
): List<ProjectFlow> = flows.map { current ->
    if (current.id != flow.id) current else current.copy(
        actions = current.actions.map { if (it.id == action.id) transform(it) else it }
    )
}
