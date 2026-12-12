package com.unboundstudio.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.unboundstudio.app.agent.AgentEvent
import com.unboundstudio.app.agent.AgentOrchestrator
import com.unboundstudio.app.agent.AgentToolScope
import com.unboundstudio.app.agent.BridgeToolCatalog
import com.unboundstudio.app.agent.LlmConfig
import com.unboundstudio.app.agent.LlmProviderClient
import com.unboundstudio.app.agent.LlmProviderType
import com.unboundstudio.app.agent.LlmSettingsRepository
import com.unboundstudio.app.agent.LlmTransport
import com.unboundstudio.app.agent.TransportResponse
import com.unboundstudio.app.bridge.BridgeGateway
import com.unboundstudio.app.bridge.GodotBridgeClient
import com.unboundstudio.app.ui.studio.VertilRealmsApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-port")
class AgentOrchestratorTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private class FakeTransport(
        private val handler: (url: String, headers: Map<String, String>, body: JSONObject) -> TransportResponse,
    ) : LlmTransport {
        val requests = CopyOnWriteArrayList<Triple<String, Map<String, String>, JSONObject>>()
        override fun postJson(url: String, headers: Map<String, String>, jsonBody: String): TransportResponse {
            val json = JSONObject(jsonBody)
            requests.add(Triple(url, headers, json))
            return handler(url, headers, json)
        }
    }

    private class FakeBridge : BridgeGateway {
        val calls = CopyOnWriteArrayList<Pair<String, JSONObject>>()
        var failFirstNodeCreate = false

        override fun llamar(herramienta: String, args: JSONObject, timeoutMs: Long): GodotBridgeClient.Respuesta {
            calls.add(herramienta to args)
            if (herramienta == "node_create" && failFirstNodeCreate) {
                failFirstNodeCreate = false
                return GodotBridgeClient.Respuesta(
                    ok = false,
                    error = "El nodo padre no existe: /root/Missing",
                    evidencia = null,
                    hashEstado = "h0",
                    latenciaMs = 2.0,
                    json = "{\"ok\":false}",
                )
            }
            val evidencia = when (herramienta) {
                "ping" -> JSONObject().put("motor", "4.8-stable").put("version_puente", "1.0.1")
                "scene_tree_walk" -> JSONObject()
                    .put("nombre", "root")
                    .put("clase", "Window")
                    .put("ruta", "/root")
                    .put("hijos", JSONArray())
                else -> JSONObject().put("ok", true).put("tool", herramienta)
            }
            return GodotBridgeClient.Respuesta(
                ok = true,
                error = null,
                evidencia = evidencia,
                hashEstado = "h_${calls.size}",
                latenciaMs = 3.5,
                json = "{\"ok\":true}",
            )
        }
    }

    private class InMemorySettingsRepo(initial: LlmConfig = LlmConfig()) : LlmSettingsRepository {
        private val flow = MutableStateFlow(initial)
        override val configFlow: Flow<LlmConfig> = flow
        override suspend fun save(config: LlmConfig) {
            flow.value = config
        }
    }

    @Test
    fun tool_catalog_covers_all_62_tools_plus_ping_and_auto_scope_bounds_selection() {
        assertEquals(64, BridgeToolCatalog.allTools.size)
        val autoTools = BridgeToolCatalog.selectTools("Crea un mundo streaming con biomas", AgentToolScope.AUTO)
        assertTrue(autoTools.size in 20..34)
        assertTrue(autoTools.any { it.name == "chunk_stream_configure" })
        assertTrue(autoTools.any { it.name == "scene_tree_walk" })
        assertTrue(autoTools.any { it.name == "studio_camera_control" })
        assertEquals(64, BridgeToolCatalog.selectTools("cualquiera", AgentToolScope.ALL_62).size)
    }

    @Test
    fun openai_anthropic_and_gemini_adapters_execute_tool_calling_and_test_connection() {
        val openAiTransport = FakeTransport { _, headers, _ ->
            assertEquals("Bearer sk-test", headers["Authorization"])
            TransportResponse(
                200,
                JSONObject().put(
                    "choices",
                    JSONArray().put(
                        JSONObject().put(
                            "message",
                            JSONObject()
                                .put("role", "assistant")
                                .put("content", JSONObject.NULL)
                                .put(
                                    "tool_calls",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("id", "call_1")
                                            .put("type", "function")
                                            .put(
                                                "function",
                                                JSONObject()
                                                    .put("name", "ping")
                                                    .put("arguments", "{\"eco\":\"byok_check\"}"),
                                            ),
                                    ),
                                ),
                        ),
                    ),
                ).toString(),
                true,
            )
        }
        val openAiRes = LlmProviderClient(openAiTransport).testConnection(
            LlmConfig(provider = LlmProviderType.OPENAI_COMPATIBLE, apiKey = "sk-test", model = "gpt-4o-mini"),
        )
        assertTrue(openAiRes.ok)
        assertTrue(openAiRes.supportsToolCalling)

        val anthropicTransport = FakeTransport { _, headers, _ ->
            assertEquals("ak-test", headers["x-api-key"])
            assertEquals("2023-06-01", headers["anthropic-version"])
            TransportResponse(
                200,
                JSONObject().put(
                    "content",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "tool_use")
                            .put("id", "toolu_1")
                            .put("name", "ping")
                            .put("input", JSONObject().put("eco", "ok")),
                    ),
                ).toString(),
                true,
            )
        }
        val anthRes = LlmProviderClient(anthropicTransport).testConnection(
            LlmConfig(provider = LlmProviderType.ANTHROPIC, apiKey = "ak-test", model = "claude-3-5-sonnet-latest"),
        )
        assertTrue(anthRes.ok)
        assertTrue(anthRes.supportsToolCalling)

        val geminiTransport = FakeTransport { url, headers, _ ->
            assertTrue(url.endsWith("/gemini-2.5-flash:generateContent"))
            assertEquals("gk-test", headers["x-goog-api-key"])
            TransportResponse(
                200,
                JSONObject().put(
                    "candidates",
                    JSONArray().put(
                        JSONObject().put(
                            "content",
                            JSONObject().put(
                                "parts",
                                JSONArray().put(
                                    JSONObject().put(
                                        "functionCall",
                                        JSONObject()
                                            .put("name", "ping")
                                            .put("args", JSONObject().put("eco", "ok")),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ).toString(),
                true,
            )
        }
        val gemRes = LlmProviderClient(geminiTransport).testConnection(
            LlmConfig(provider = LlmProviderType.GEMINI, apiKey = "gk-test", model = "gemini-2.5-flash"),
        )
        assertTrue(gemRes.ok)
        assertTrue(gemRes.supportsToolCalling)
    }

    @Test
    fun orchestrator_runs_inspect_act_error_recovery_and_completes() = runTest {
        val bridge = FakeBridge().apply { failFirstNodeCreate = true }
        var turn = 0
        val transport = FakeTransport { _, _, body ->
            turn++
            when (turn) {
                1 -> TransportResponse(
                    200,
                    geminiToolCallJson("scene_tree_walk", JSONObject().put("ruta", "/root"), "Inspeccionando escena"),
                    true,
                )
                2 -> TransportResponse(
                    200,
                    geminiToolCallJson(
                        "node_create",
                        JSONObject().put("padre", "/root/Missing").put("clase", "Node3D").put("nombre", "Arena"),
                    ),
                    true,
                )
                3 -> {
                    val contentsStr = body.getJSONArray("contents").toString()
                    assertTrue(contentsStr.contains("El nodo padre no existe"))
                    TransportResponse(
                        200,
                        geminiToolCallJson(
                            "node_create",
                            JSONObject().put("padre", "/root").put("clase", "Node3D").put("nombre", "Arena"),
                        ),
                        true,
                    )
                }
                else -> TransportResponse(
                    200,
                    JSONObject().put(
                        "candidates",
                        JSONArray().put(
                            JSONObject().put(
                                "content",
                                JSONObject().put(
                                    "parts",
                                    JSONArray().put(JSONObject().put("text", "Arena creada y verificada en /root/Arena.")),
                                ),
                            ),
                        ),
                    ).toString(),
                    true,
                )
            }
        }

        val orchestrator = AgentOrchestrator(bridge, LlmProviderClient(transport))
        val events = orchestrator.run(
            "Crea una arena 3D",
            LlmConfig(provider = LlmProviderType.GEMINI, apiKey = "gk-demo", model = "gemini-2.5-flash"),
        ).toList()

        val completed = events.filterIsInstance<AgentEvent.Completed>().firstOrNull()
        assertTrue(completed != null)
        assertEquals(4, completed!!.stepsUsed)
        assertEquals(3, completed.toolCallsExecuted)
        assertEquals(listOf("scene_tree_walk", "node_create", "node_create"), bridge.calls.map { it.first })
        assertFalse(events.any { it is AgentEvent.Failed })
    }

    @Test
    fun settings_byok_config_and_studio_ai_prompt_execute_real_orchestrator_in_ui() {
        val bridge = FakeBridge()
        val repo = InMemorySettingsRepo()
        var llmStep = 0
        val transport = FakeTransport { _, _, body ->
            llmStep++
            val bodyStr = body.toString()
            if (bodyStr.contains("byok_check") || bodyStr.contains("comprobación rápida")) {
                TransportResponse(200, geminiToolCallJson("ping", JSONObject().put("eco", "byok_check")), true)
            } else if (llmStep <= 2) {
                TransportResponse(
                    200,
                    geminiToolCallJson(
                        "node_create",
                        JSONObject().put("padre", "/root").put("clase", "Node3D").put("nombre", "ByokArena"),
                    ),
                    true,
                )
            } else {
                TransportResponse(
                    200,
                    JSONObject().put(
                        "candidates",
                        JSONArray().put(
                            JSONObject().put(
                                "content",
                                JSONObject().put(
                                    "parts",
                                    JSONArray().put(JSONObject().put("text", "Listo: ByokArena añadido en Godot.")),
                                ),
                            ),
                        ),
                    ).toString(),
                    true,
                )
            }
        }

        composeRule.setContent {
            VertilRealmsApp(
                cliente = bridge,
                puenteListo = { true },
                settingsStore = repo,
                llmClient = LlmProviderClient(transport),
            )
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            bridge.calls.any { it.first == "scene_tree_walk" }
        }

        // Configurar BYOK desde Ajustes y probar conexión tool-calling
        composeRule.onNodeWithTag("nav_ajustes").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("byok_api_key_input").performTextInput("gk-live-demo")
        composeRule.onNodeWithTag("byok_test_connection_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            transport.requests.isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("byok_test_result").assertIsDisplayed()

        // Ejecutar prompt en Estudio usando el Orquestador BYOK
        composeRule.onNodeWithTag("nav_estudio").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("panel_state_expandido").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_prompt_input").performTextInput("Crea arena BYOK")
        composeRule.onNodeWithTag("workspace_prompt_send_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            ShadowLooper.idleMainLooper()
            bridge.calls.any { it.first == "node_create" && it.second.optString("nombre") == "ByokArena" } &&
                transport.requests.size >= 3
        }
        composeRule.waitForIdle()
        ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_agent_feed").assertIsDisplayed()
        composeRule.onNodeWithText("Resumen (2 pasos)").assertIsDisplayed()
        composeRule.onAllNodesWithText("Listo: ByokArena añadido en Godot.").onFirst().assertIsDisplayed()
    }

    private fun geminiToolCallJson(name: String, args: JSONObject, thoughtText: String? = null): String {
        val parts = JSONArray()
        if (!thoughtText.isNullOrBlank()) {
            parts.put(JSONObject().put("text", thoughtText))
        }
        parts.put(
            JSONObject().put(
                "functionCall",
                JSONObject().put("name", name).put("args", args),
            ),
        )
        return JSONObject().put(
            "candidates",
            JSONArray().put(
                JSONObject().put(
                    "content",
                    JSONObject().put("parts", parts),
                ),
            ),
        ).toString()
    }
}
