package com.unboundstudio.app.agent

import com.unboundstudio.app.bridge.BridgeGateway
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Orquestador Tool-Calling BYOK de Fase 4 (plan.md §8.2 & §9):
 * Ejecuta el ciclo inspect -> plan -> act -> verify -> save contra el motor Godot real.
 */
class AgentOrchestrator(
    private val bridge: BridgeGateway,
    private val llmClient: LlmProviderClient = LlmProviderClient(),
) {

    fun run(prompt: String, config: LlmConfig): Flow<AgentEvent> = flow {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            emit(AgentEvent.Failed("El prompt está vacío.", 0))
            return@flow
        }
        if (!config.isConfigured) {
            emit(AgentEvent.Failed("Configura tu API Key BYOK y modelo en Ajustes para usar el Agente IA.", 0))
            return@flow
        }

        val maxSteps = config.normalizedMaxSteps()
        val tools = BridgeToolCatalog.selectTools(cleanPrompt, config.toolScope)
        emit(
            AgentEvent.Started(
                prompt = cleanPrompt,
                provider = config.provider,
                model = config.model,
                toolCount = tools.size,
                maxSteps = maxSteps,
            ),
        )

        val systemPrompt = buildSystemPrompt(config)
        val history = mutableListOf<LlmMessage>(
            LlmMessage.User(cleanPrompt),
        )

        var stepsUsed = 0
        var toolCallsExecuted = 0

        try {
            while (stepsUsed < maxSteps) {
                coroutineContext.ensureActive()
                stepsUsed++
                emit(AgentEvent.Thinking(step = stepsUsed, maxSteps = maxSteps))

                val turn = withContext(Dispatchers.IO) {
                    llmClient.generateTurn(
                        config = config,
                        systemPrompt = systemPrompt,
                        messages = history,
                        tools = tools,
                    )
                }

                if (!turn.text.isNullOrBlank()) {
                    emit(AgentEvent.AssistantThought(step = stepsUsed, text = turn.text))
                }

                history.add(LlmMessage.Assistant(text = turn.text, toolCalls = turn.toolCalls))

                if (turn.toolCalls.isEmpty()) {
                    val summary = turn.text?.takeIf { it.isNotBlank() }
                        ?: "Construcción completada en Godot ($toolCallsExecuted llamadas al puente)."
                    emit(
                        AgentEvent.Completed(
                            finalMessage = summary,
                            stepsUsed = stepsUsed,
                            toolCallsExecuted = toolCallsExecuted,
                        ),
                    )
                    return@flow
                }

                for (call in turn.toolCalls) {
                    coroutineContext.ensureActive()
                    val argsText = call.arguments.toString()
                    emit(
                        AgentEvent.ToolExecuting(
                            step = stepsUsed,
                            toolName = call.name,
                            argsSummary = argsText.take(120),
                        ),
                    )

                    val resp = withContext(Dispatchers.IO) {
                        bridge.llamar(call.name, call.arguments)
                    }
                    toolCallsExecuted++

                    val resultSummary = if (resp.ok) {
                        resp.evidencia?.toString()?.take(140) ?: "ok"
                    } else {
                        resp.error ?: "Error en ${call.name}"
                    }
                    emit(
                        AgentEvent.ToolCompleted(
                            step = stepsUsed,
                            toolName = call.name,
                            ok = resp.ok,
                            summary = resultSummary,
                            latencyMs = resp.latenciaMs,
                        ),
                    )

                    val toolPayload = JSONObject()
                        .put("ok", resp.ok)
                        .put("error", resp.error ?: JSONObject.NULL)
                        .put("evidencia", resp.evidencia ?: JSONObject.NULL)
                        .put("hash_estado", resp.hashEstado ?: JSONObject.NULL)
                        .toString()
                    history.add(
                        LlmMessage.ToolResult(
                            toolCallId = call.id,
                            toolName = call.name,
                            contentJson = toolPayload,
                        ),
                    )
                }

                compactHistoryIfNeeded(history)
            }

            emit(
                AgentEvent.Failed(
                    error = "Se alcanzó el límite configurado de $maxSteps pasos.",
                    stepsUsed = stepsUsed,
                ),
            )
        } catch (_: CancellationException) {
            emit(AgentEvent.Cancelled(stepsUsed = stepsUsed))
        } catch (e: Exception) {
            emit(
                AgentEvent.Failed(
                    error = e.message ?: "Error en el orquestador LLM",
                    stepsUsed = stepsUsed,
                ),
            )
        }
    }

    /**
     * Mantiene la ventana de historial manejable conservando siempre el prompt original
     * y los turnos más recientes para no exceder el contexto en sesiones largas (plan.md §8.6).
     */
    private fun compactHistoryIfNeeded(history: MutableList<LlmMessage>) {
        val maxMessages = 36
        if (history.size <= maxMessages) return
        val firstPrompt = history.first()
        var cutIndex = history.size - 24
        while (cutIndex < history.size && history[cutIndex] is LlmMessage.ToolResult) {
            cutIndex++
        }
        if (cutIndex <= 1 || cutIndex >= history.size) return
        val tail = history.subList(cutIndex, history.size).toList()
        history.clear()
        history.add(firstPrompt)
        history.add(
            LlmMessage.User(
                "[Resumen de contexto: continúa desde el estado actual de Godot; si necesitas revisar el árbol usa scene_tree_walk.]",
            ),
        )
        history.addAll(tail)
    }

    private fun buildSystemPrompt(config: LlmConfig): String = """
        Eres el director autónomo de producción de videojuegos 3D de VertilRealms sobre Godot 4.8 real.
        Idioma de respuesta para el usuario: ${config.responseLanguage}.

        PRINCIPIO DE CONSTRUCCIÓN PROGRESIVA EN VIVO:
        El usuario observa el viewport 3D en tiempo real mientras trabajas. Construye por capas ordenadas para que cada elemento aparezca inmediatamente en pantalla:
        1. Inspecciona /root (scene_tree_walk) y asegura el nodo raíz /root/VertilSandbox (node_create padre="/root", clase="Node3D", nombre="VertilSandbox").
        2. Entorno e iluminación primero: environment_setup + light_setup_shadows + suelo/terreno bajo /root/VertilSandbox.
        3. Geometría y mundo visibles paso a paso (props, árboles, edificios, obstáculos, personajes):
           - Usa CSGBox3D / CSGSphere3D / CSGCylinder3D (ajustando size/radius/height y position) o MeshInstance3D asignando su propiedad "mesh" con {"${'$'}type":"BoxMesh","size":{"${'$'}type":"Vector3","x":2,"y":1,"z":2}} (o SphereMesh, CylinderMesh, CapsuleMesh, PlaneMesh). Nunca dejes un MeshInstance3D vacío sin malla.
           - Aplica materiales PBR (material_create_pbr + material_assign_mesh con albedo_color/metallic/roughness) inmediatamente después de crear cada bloque o grupo.
        4. Mecánicas, partículas, animaciones y controles: animation_add_clip + animation_play_control, particles_emit_setup, touch_controls_attach, y scripts GDScript (script_write -> script_compile -> script_attach) respetando el sandbox (sin OS, HTTPRequest, WebSocketPeer, Thread ni DirAccess/FileAccess fuera de res://).
        5. Encuadra y verifica: llama studio_camera_control(accion="focus") para mostrar el conjunto construido, revisa game_errors y guarda la escena con resource_save si el usuario pidió un proyecto completo.

        REGLAS DEL PUENTE:
        - Todo cambio debe ejecutarse llamando herramientas reales; nunca asumas que algo existe sin confirmarlo con {ok, error, evidencia, hash_estado}.
        - Si una herramienta responde ok=false, lee el campo 'error' y corrígelo en el siguiente paso.
        - Al finalizar, responde brevemente en lenguaje natural qué mundo o juego construiste y verificaste.
    """.trimIndent()
}
