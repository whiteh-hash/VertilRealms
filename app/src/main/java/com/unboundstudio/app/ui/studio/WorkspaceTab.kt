package com.unboundstudio.app.ui.studio

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.unboundstudio.app.ui.theme.VertilRealmsMark

@Composable
fun WorkspaceTab(state: StudioUiState, vm: StudioViewModel) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("workspace_root"),
    ) {
        val isLandscape = maxWidth > maxHeight || maxWidth >= 600.dp
        val expandedPortraitHeight = (maxHeight * 0.58f).coerceIn(280.dp, 520.dp)
        val expandedLandscapeWidth = (maxWidth * 0.46f).coerceIn(300.dp, 430.dp)

        // Capa 1 (centro libre): solo barra superior flotante; el resto del viewport
        // permanece 100% transparente y sin consumidores táctiles sobre GodotFragment.
        StudioTopToolbar(
            state = state,
            onRefreshTree = { vm.refrescarArbolEscena() },
            onStopScene = { vm.detenerEscenaActiva() },
            onEnterImmersive = { vm.setImmersiveMode(true) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )

        // Capa 2 (panel desplegable de 3 estados: OCULTO / COMPACTO / EXPANDIDO)
        when (state.panelState) {
            StudioPanelState.OCULTO -> {
                HiddenPanelRevealPill(
                    onReveal = { vm.setPanelState(StudioPanelState.COMPACTO) },
                    modifier = Modifier
                        .align(if (isLandscape) Alignment.BottomEnd else Alignment.BottomCenter)
                        .padding(12.dp),
                )
            }

            StudioPanelState.COMPACTO -> {
                CompactStudioDock(
                    state = state,
                    vm = vm,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .widthIn(max = if (isLandscape) 620.dp else Dp.Unspecified)
                        .padding(horizontal = if (isLandscape) 16.dp else 0.dp, vertical = if (isLandscape) 8.dp else 0.dp)
                        .imePadding(),
                )
            }

            StudioPanelState.EXPANDIDO -> {
                if (isLandscape) {
                    ExpandedStudioDockLandscape(
                        state = state,
                        vm = vm,
                        dockWidth = expandedLandscapeWidth,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(top = 60.dp, end = 8.dp, bottom = 8.dp)
                            .imePadding(),
                    )
                } else {
                    ExpandedStudioSheetPortrait(
                        state = state,
                        vm = vm,
                        targetHeight = expandedPortraitHeight,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .imePadding(),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioTopToolbar(
    state: StudioUiState,
    onRefreshTree: () -> Unit,
    onStopScene: () -> Unit,
    onEnterImmersive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VertilRealmsMark(modifier = Modifier.size(18.dp))
                Text(
                    text = if (state.activeGameScene != null) {
                        state.activeGameScene.substringAfterLast('/')
                    } else if (state.motorConectado) {
                        "Godot ${state.versionMotor}"
                    } else {
                        "Iniciando…"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.motorConectado) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = onRefreshTree,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("workspace_refresh_tree"),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Box(
                    modifier = Modifier.padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refrescar árbol de escena",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (state.activeGameScene != null) {
                Surface(
                    onClick = onStopScene,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("workspace_stop_scene"),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.92f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = "Detener escena activa",
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Stop",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onError,
                        )
                    }
                }
            }

            Surface(
                onClick = onEnterImmersive,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("immersive_mode_button"),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = "Entrar en modo inmersivo",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Inmersivo",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun HiddenPanelRevealPill(
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestReveal by rememberUpdatedState(onReveal)
    val dragThresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
    var dragAccumulated by remember { mutableFloatStateOf(0f) }
    var triggered by remember { mutableStateOf(false) }

    Surface(
        onClick = onReveal,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("panel_reveal_handle")
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        dragAccumulated = 0f
                        triggered = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccumulated += dragAmount
                        if (!triggered && dragAccumulated <= -dragThresholdPx) {
                            triggered = true
                            latestReveal()
                        }
                    },
                    onDragEnd = {
                        dragAccumulated = 0f
                        triggered = false
                    },
                )
            },
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowUp,
                contentDescription = "Mostrar panel del estudio",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Mostrar estudio",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun CompactStudioDock(
    state: StudioUiState,
    vm: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("studio_panel_compacto"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PanelDragControlsHeader(
                panelState = state.panelState,
                subtitle = state.agentStatusText ?: state.lastPromptStatus ?: "Toca o arrastra para expandir herramientas",
                onHide = { vm.setPanelState(StudioPanelState.OCULTO) },
                onCompact = { vm.setPanelState(StudioPanelState.COMPACTO) },
                onExpand = { vm.setPanelState(StudioPanelState.EXPANDIDO) },
                onDragUp = { vm.stepPanelUp() },
                onDragDown = { vm.stepPanelDown() },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.promptInput,
                    onValueChange = { vm.updatePromptInput(it) },
                    placeholder = {
                        Text(
                            if (state.llmConfig.isConfigured) {
                                "Pide al Agente IA (${state.llmConfig.model})…"
                            } else {
                                "Describe un cambio en Godot…"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("compact_prompt_input"),
                )
                if (state.agentRunning) {
                    FilledIconButton(
                        onClick = { vm.detenerAgenteIa() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("compact_agent_stop"),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = "Detener agente IA",
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = { vm.enviarPromptEstudio() },
                        enabled = state.motorConectado && !state.ocupado && state.promptInput.isNotBlank(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("compact_prompt_send"),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Enviar instrucción a Godot",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedStudioSheetPortrait(
    state: StudioUiState,
    vm: StudioViewModel,
    targetHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "studio_sheet_height",
    )

    Surface(
        modifier = modifier
            .height(animatedHeight)
            .testTag("studio_panel_expandido"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 8.dp,
    ) {
        ExpandedPanelBody(state = state, vm = vm, allowHorizontalDismiss = false)
    }
}

@Composable
private fun ExpandedStudioDockLandscape(
    state: StudioUiState,
    vm: StudioViewModel,
    dockWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val animatedWidth by animateDpAsState(
        targetValue = dockWidth,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "studio_dock_width",
    )

    Surface(
        modifier = modifier
            .width(animatedWidth)
            .fillMaxHeight()
            .testTag("studio_panel_expandido"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 8.dp,
    ) {
        ExpandedPanelBody(state = state, vm = vm, allowHorizontalDismiss = true)
    }
}

@Composable
private fun ExpandedPanelBody(
    state: StudioUiState,
    vm: StudioViewModel,
    allowHorizontalDismiss: Boolean,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            PanelDragControlsHeader(
                panelState = state.panelState,
                subtitle = "Estudio en vivo · ${state.sceneNodes.size} nodos",
                onHide = { vm.setPanelState(StudioPanelState.OCULTO) },
                onCompact = { vm.setPanelState(StudioPanelState.COMPACTO) },
                onExpand = { vm.setPanelState(StudioPanelState.EXPANDIDO) },
                onDragUp = { vm.stepPanelUp() },
                onDragDown = { vm.stepPanelDown() },
                allowHorizontalDismiss = allowHorizontalDismiss,
            )
        }

        TabRow(
            selectedTabIndex = state.workspaceSubTab.ordinal,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
        ) {
            WorkspaceSubTab.entries.forEach { sub ->
                Tab(
                    selected = state.workspaceSubTab == sub,
                    onClick = { vm.selectWorkspaceSubTab(sub) },
                    modifier = Modifier.testTag("workspace_subtab_${sub.name.lowercase()}"),
                    text = {
                        Text(
                            text = sub.etiqueta,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    },
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (state.workspaceSubTab) {
                WorkspaceSubTab.PROMPT -> WorkspacePromptPane(state = state, vm = vm)
                WorkspaceSubTab.REGISTRO -> WorkspaceToolsLogPane(state = state)
                WorkspaceSubTab.ESCENA -> WorkspaceSceneTreePane(state = state, vm = vm)
                WorkspaceSubTab.INSPECTOR -> WorkspaceInspectorPane(state = state, vm = vm)
            }
        }
    }
}

@Composable
private fun PanelDragControlsHeader(
    panelState: StudioPanelState,
    subtitle: String,
    onHide: () -> Unit,
    onCompact: () -> Unit,
    onExpand: () -> Unit,
    onDragUp: () -> Unit,
    onDragDown: () -> Unit,
    allowHorizontalDismiss: Boolean = false,
) {
    val latestUp by rememberUpdatedState(onDragUp)
    val latestDown by rememberUpdatedState(onDragDown)
    val thresholdPx = with(LocalDensity.current) { 28.dp.toPx() }
    var dragY by remember { mutableFloatStateOf(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var handled by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_panel_drag_handle")
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = {
                        dragY = 0f
                        handled = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        dragY += dragAmount
                        if (!handled && dragY <= -thresholdPx) {
                            handled = true
                            latestUp()
                        } else if (!handled && dragY >= thresholdPx) {
                            handled = true
                            latestDown()
                        }
                    },
                    onDragEnd = {
                        dragY = 0f
                        handled = false
                    },
                )
            }
            .then(
                if (allowHorizontalDismiss) {
                    Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                dragX = 0f
                                handled = false
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                dragX += dragAmount
                                if (!handled && dragX >= thresholdPx) {
                                    handled = true
                                    latestDown()
                                }
                            },
                            onDragEnd = {
                                dragX = 0f
                                handled = false
                            },
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 4.dp)
                    .background(
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(999.dp),
                    ),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = "Arrastrar panel",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (panelState != StudioPanelState.OCULTO) {
                    IconButton(
                        onClick = onHide,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("panel_state_oculto"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VisibilityOff,
                            contentDescription = "Ocultar panel",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (panelState == StudioPanelState.EXPANDIDO) {
                    IconButton(
                        onClick = onCompact,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("panel_state_compacto"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Contraer panel a compacto",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    IconButton(
                        onClick = onExpand,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("panel_state_expandido"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowUp,
                            contentDescription = "Expandir panel del estudio",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
