package com.unboundstudio.app.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unboundstudio.app.ui.theme.JetBrainsMonoFontFamily

@Composable
fun WorkspacePromptPane(state: StudioUiState, vm: StudioViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("workspace_byok_banner"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (state.llmConfig.isConfigured) {
                        "Agente BYOK: ${state.llmConfig.provider.displayName} · ${state.llmConfig.model}"
                    } else {
                        "Modo directo (sin API Key BYOK)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.llmConfig.isConfigured) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { vm.selectTab(StudioTab.AJUSTES) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("workspace_open_byok_settings"),
                ) {
                    Text(if (state.llmConfig.isConfigured) "Ajustar" else "Configurar")
                }
            }
        }

        OutlinedTextField(
            value = state.promptInput,
            onValueChange = { vm.updatePromptInput(it) },
            label = { Text("Instrucción al estudio o comando <herramienta> {json}") },
            placeholder = { Text("Ej. Crea un juego de plataformas con monedas o node_create {...}") },
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("workspace_prompt_input"),
        )

        if (state.agentRunning) {
            Button(
                onClick = { vm.detenerAgenteIa() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("workspace_agent_stop_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp).size(18.dp),
                )
                Text(state.agentStatusText ?: "Detener agente IA")
            }
        } else {
            Button(
                onClick = { vm.enviarPromptEstudio() },
                enabled = state.motorConectado && !state.ocupado && state.promptInput.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("workspace_prompt_send_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp).size(18.dp),
                )
                Text(
                    if (state.llmConfig.isConfigured) {
                        "Construir con Agente IA"
                    } else {
                        "Aplicar en Godot real"
                    },
                )
            }
        }

        if (!state.lastPromptStatus.isNullOrBlank()) {
            Text(
                text = state.lastPromptStatus,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.testTag("workspace_prompt_status"),
            )
        }

        if (state.agentMessages.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("workspace_agent_feed"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.agentMessages.take(8).forEach { msg ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            1.dp,
                            when {
                                msg.isError -> MaterialTheme.colorScheme.error
                                msg.isUser -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.outline
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = msg.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    msg.isError -> MaterialTheme.colorScheme.error
                                    msg.isUser -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.tertiary
                                },
                            )
                            Text(
                                text = msg.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "Acciones rápidas en vivo",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = false,
                onClick = { vm.construirMundoStreamingFase3() },
                enabled = state.motorConectado && !state.ocupado,
                modifier = Modifier.testTag("prompt_chip_world_f3"),
                label = { Text("Mundo 3D") },
            )
            FilterChip(
                selected = false,
                onClick = { vm.construirShowcasePresentacionFase2() },
                enabled = state.motorConectado && !state.ocupado,
                modifier = Modifier.testTag("prompt_chip_fx_f2"),
                label = { Text("FX 3D") },
            )
            FilterChip(
                selected = false,
                onClick = { vm.ejecutarEscenaGuardada("res://generado/fase3_world_showcase.tscn") },
                enabled = state.motorConectado && !state.ocupado,
                modifier = Modifier.testTag("prompt_chip_run_showcase"),
                label = { Text("Showcase") },
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Terminal,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Llamada directa al puente (62 herramientas)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = state.customToolName,
            onValueChange = { vm.updateCustomTool(it, state.customArgsJson) },
            label = { Text("Herramienta") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("workspace_tool_name_input"),
        )

        OutlinedTextField(
            value = state.customArgsJson,
            onValueChange = { vm.updateCustomTool(state.customToolName, it) },
            label = { Text("Argumentos JSON") },
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("workspace_tool_args_input"),
        )

        OutlinedButton(
            onClick = { vm.ejecutarHerramientaPersonalizada() },
            enabled = state.motorConectado && !state.ocupado,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("workspace_execute_tool_button"),
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.padding(end = 6.dp),
            )
            Text("Ejecutar herramienta en Godot")
        }
    }
}

@Composable
fun WorkspaceToolsLogPane(state: StudioUiState) {
    if (state.logs.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .testTag("workspace_logs_empty"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Aún no hay llamadas registradas en el puente.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("workspace_logs_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(state.logs) { log ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(
                    1.dp,
                    if (log.ok) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${if (log.ok) "OK" else "ERR"} · ${log.herramienta}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (log.ok) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = "${"%.2f".format(log.latenciaMs)} ms",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = log.resumen,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun WorkspaceSceneTreePane(state: StudioUiState, vm: StudioViewModel) {
    if (state.sceneNodes.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .testTag("workspace_scene_empty"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Toca Refrescar para leer el árbol vivo de Godot",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("workspace_scene_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(state.sceneNodes, key = { it.ruta }) { node ->
            val selected = state.selectedNode?.ruta == node.ruta
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (node.profundidad.coerceAtMost(5) * 12).dp)
                    .minimumInteractiveComponentSize()
                    .testTag("scene_node_${node.nombre}")
                    .clickable { vm.seleccionarNodoParaInspector(node.ruta) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = node.nombre,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = node.clase,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
fun WorkspaceInspectorPane(state: StudioUiState, vm: StudioViewModel) {
    val node = state.selectedNode
    if (node == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .testTag("workspace_inspector_empty"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Selecciona un nodo en Escena para editar sus propiedades reales en Godot.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var x by remember(node.ruta, node.posX) { mutableFloatStateOf(node.posX) }
    var y by remember(node.ruta, node.posY) { mutableFloatStateOf(node.posY) }
    var z by remember(node.ruta, node.posZ) { mutableFloatStateOf(node.posZ) }
    var rotY by remember(node.ruta, node.rotY) { mutableFloatStateOf(node.rotY) }
    var visible by remember(node.ruta, node.visible) { mutableStateOf(node.visible) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("workspace_inspector_content"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = node.ruta,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (node.is3D) {
                TransformSliderRow("Pos X", x, -25f..25f) { x = it }
                TransformSliderRow("Pos Y", y, -10f..25f) { y = it }
                TransformSliderRow("Pos Z", z, -25f..25f) { z = it }
                TransformSliderRow("Rot Y", rotY, -180f..180f) { rotY = it }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Visible", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = visible,
                    onCheckedChange = { visible = it },
                    modifier = Modifier.testTag("inspector_visible_switch"),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { vm.seleccionarNodoParaInspector(node.ruta) },
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("inspector_reload_button"),
            ) {
                Text("Releer")
            }
            Button(
                onClick = { vm.aplicarTransformacionNodo(x, y, z, rotY, visible) },
                enabled = !state.ocupado,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("inspector_apply_button"),
            ) {
                Text("Aplicar")
            }
        }
    }
}

@Composable
private fun TransformSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(
                "%.2f".format(value),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Slider(value = value.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}
