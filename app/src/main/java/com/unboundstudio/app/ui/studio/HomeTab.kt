package com.unboundstudio.app.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.unboundstudio.app.R
import com.unboundstudio.app.ui.theme.VertilRealmsMark

@Composable
fun HomeTab(state: StudioUiState, vm: StudioViewModel) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    VertilRealmsMark(modifier = Modifier.size(38.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.brand_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (state.motorConectado) {
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Text(
                            text = if (state.motorConectado) "Godot ${state.versionMotor}" else "Iniciando…",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.motorConectado) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Estudio agnóstico sobre Godot 4.8",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = state.estadoMotor,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { vm.selectTab(StudioTab.ESTUDIO) },
                            enabled = state.motorConectado,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("open_live_studio_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Text("Abrir Estudio en Vivo")
                        }
                    }
                }
            }

            item {
                val cfg = state.llmConfig
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (cfg.isConfigured) {
                                    "Orquestador BYOK · ${cfg.provider.displayName}"
                                } else {
                                    "Orquestador IA BYOK (Fase 4)"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (cfg.isConfigured) {
                                    "${cfg.model} · máx ${cfg.normalizedMaxSteps()} pasos"
                                } else {
                                    "Configura tu API Key (Gemini, OpenAI o Anthropic) para construir juegos desde prompts."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = { vm.selectTab(StudioTab.AJUSTES) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_configure_byok_button"),
                        ) {
                            Text(if (cfg.isConfigured) "Ajustar" else "Configurar")
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Construcción en vivo vía Puente",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Card(
                        onClick = { vm.construirMundoStreamingFase3() },
                        enabled = state.motorConectado && !state.ocupado,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("blueprint_fase3_world"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Landscape,
                                contentDescription = "Mundo Streaming Fase 3",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text("Mundo Streaming", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Chunks, bioma, cielo y MultiMesh (Fase 3)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Card(
                        onClick = { vm.construirShowcasePresentacionFase2() },
                        enabled = state.motorConectado && !state.ocupado,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("blueprint_fase2_visual"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Widgets,
                                contentDescription = "Showcase Visual Fase 2",
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            Text("Escena 3D + FX", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Sombras, partículas y cámara orbital (Fase 2)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Escenas del runtime",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            item {
                SceneLaunchCard(
                    titulo = "Showcase Fase 3 (Streaming + MultiMesh)",
                    ruta = "res://generado/fase3_world_showcase.tscn",
                    activa = state.activeGameScene == "res://generado/fase3_world_showcase.tscn",
                    habilitado = state.motorConectado && !state.ocupado,
                    onRun = { vm.ejecutarEscenaGuardada("res://generado/fase3_world_showcase.tscn") },
                    onStop = { vm.detenerEscenaActiva() },
                )
            }

            item {
                SceneLaunchCard(
                    titulo = "Showcase Fase 2 (PBR + Shader + Audio 3D)",
                    ruta = "res://generado/fase2_showcase.tscn",
                    activa = state.activeGameScene == "res://generado/fase2_showcase.tscn",
                    habilitado = state.motorConectado && !state.ocupado,
                    onRun = { vm.ejecutarEscenaGuardada("res://generado/fase2_showcase.tscn") },
                    onStop = { vm.detenerEscenaActiva() },
                )
            }

            item {
                SceneLaunchCard(
                    titulo = "Endless Runner (Validación Capa 0)",
                    ruta = "res://generado/endless_runner.tscn",
                    activa = state.activeGameScene == "res://generado/endless_runner.tscn",
                    habilitado = state.motorConectado && !state.ocupado,
                    onRun = { vm.ejecutarEscenaGuardada("res://generado/endless_runner.tscn") },
                    onStop = { vm.detenerEscenaActiva() },
                )
            }
        }
    }
}

@Composable
private fun SceneLaunchCard(
    titulo: String,
    ruta: String,
    activa: Boolean,
    habilitado: Boolean,
    onRun: () -> Unit,
    onStop: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (activa) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(titulo, style = MaterialTheme.typography.titleMedium)
                Text(
                    ruta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = if (activa) onStop else onRun,
                enabled = habilitado,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = if (activa) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (activa) "Detener escena" else "Ejecutar escena",
                )
                Text(
                    text = if (activa) "Detener" else "Ejecutar",
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}
