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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.unboundstudio.app.R
import com.unboundstudio.app.ui.theme.VertilRealmsMark

@Composable
fun HomeTab(state: StudioUiState, vm: StudioViewModel) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VertilRealmsMark(modifier = Modifier.size(30.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = state.estadoMotor,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(
                        onClick = { vm.selectTab(StudioTab.ESTUDIO) },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_live_studio_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Volver al viewport 3D",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Viewport 3D",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            item {
                val cfg = state.llmConfig
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (cfg.isConfigured) {
                                    "Director IA · ${cfg.provider.displayName}"
                                } else {
                                    "Director IA BYOK"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (cfg.isConfigured) {
                                    "${cfg.model} · máx ${cfg.normalizedMaxSteps()} pasos"
                                } else {
                                    "Conecta Gemini, OpenAI o Anthropic para crear videojuegos desde prompts."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        FilledTonalButton(
                            onClick = { vm.selectTab(StudioTab.AJUSTES) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_configure_byok_button"),
                        ) {
                            Text(if (cfg.isConfigured) "Ajustar" else "Configurar", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Entornos base en vivo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Card(
                        onClick = { vm.construirMundoStreamingFase3() },
                        enabled = state.motorConectado && !state.ocupado,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("blueprint_fase3_world"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Landscape,
                                contentDescription = "Mundo Streaming",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text("Mundo Streaming", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Chunks, bioma y cielo",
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
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Widgets,
                                contentDescription = "Escena 3D + FX",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text("Escena 3D + FX", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Sombras y partículas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Escenas guardadas del runtime",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                SceneLaunchCard(
                    titulo = "Mundo Streaming + MultiMesh",
                    ruta = "res://generado/fase3_world_showcase.tscn",
                    activa = state.activeGameScene == "res://generado/fase3_world_showcase.tscn",
                    habilitado = state.motorConectado && !state.ocupado,
                    onRun = { vm.ejecutarEscenaGuardada("res://generado/fase3_world_showcase.tscn") },
                    onStop = { vm.detenerEscenaActiva() },
                )
            }

            item {
                SceneLaunchCard(
                    titulo = "Presentación PBR + Shader + Audio 3D",
                    ruta = "res://generado/fase2_showcase.tscn",
                    activa = state.activeGameScene == "res://generado/fase2_showcase.tscn",
                    habilitado = state.motorConectado && !state.ocupado,
                    onRun = { vm.ejecutarEscenaGuardada("res://generado/fase2_showcase.tscn") },
                    onStop = { vm.detenerEscenaActiva() },
                )
            }

            item {
                SceneLaunchCard(
                    titulo = "Endless Runner 3D",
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
        border = BorderStroke(
            1.dp,
            if (activa) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    titulo,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    ruta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = if (activa) onStop else onRun,
                enabled = habilitado,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = if (activa) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (activa) "Detener escena" else "Ejecutar escena",
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = if (activa) "Detener" else "Abrir",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 3.dp),
                )
            }
        }
    }
}

