package com.unboundstudio.app.agent

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class TransportResponse(
    val statusCode: Int,
    val body: String,
    val isSuccessful: Boolean,
)

interface LlmTransport {
    fun postJson(url: String, headers: Map<String, String>, jsonBody: String): TransportResponse
}

class OkHttpLlmTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) : LlmTransport {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override fun postJson(url: String, headers: Map<String, String>, jsonBody: String): TransportResponse {
        val builder = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(jsonMediaType))
        headers.forEach { (k, v) -> builder.addHeader(k, v) }
        return client.newCall(builder.build()).execute().use { resp ->
            TransportResponse(
                statusCode = resp.code,
                body = resp.body?.string().orEmpty(),
                isSuccessful = resp.isSuccessful,
            )
        }
    }
}

class LlmProviderException(message: String, val statusCode: Int? = null) : RuntimeException(message)

/**
 * Adaptador BYOK agnóstico para proveedores LLM con soporte nativo de tool-calling:
 * - OpenAI-compatible (/v1/chat/completions)
 * - Anthropic Messages (/v1/messages)
 * - Gemini generateContent (/v1beta/models/{model}:generateContent)
 */
class LlmProviderClient(
    private val transport: LlmTransport = OkHttpLlmTransport(),
) {

    fun generateTurn(
        config: LlmConfig,
        systemPrompt: String,
        messages: List<LlmMessage>,
        tools: List<ToolDefinition>,
    ): LlmTurnResponse {
        if (config.apiKey.isBlank()) {
            throw LlmProviderException("Falta configurar la API Key BYOK en Ajustes.")
        }
        val (url, headers, payload) = when (config.provider) {
            LlmProviderType.OPENAI_COMPATIBLE -> buildOpenAiRequest(config, systemPrompt, messages, tools)
            LlmProviderType.ANTHROPIC -> buildAnthropicRequest(config, systemPrompt, messages, tools)
            LlmProviderType.GEMINI -> buildGeminiRequest(config, systemPrompt, messages, tools)
        }

        val response = try {
            transport.postJson(url, headers, payload.toString())
        } catch (e: IOException) {
            throw LlmProviderException("Error de red con ${config.provider.displayName}: ${e.message}")
        }

        if (!response.isSuccessful) {
            val detail = extractProviderError(response.body)
            throw LlmProviderException(
                "${config.provider.displayName} HTTP ${response.statusCode}: $detail",
                response.statusCode,
            )
        }

        return when (config.provider) {
            LlmProviderType.OPENAI_COMPATIBLE -> parseOpenAiResponse(response.body)
            LlmProviderType.ANTHROPIC -> parseAnthropicResponse(response.body)
            LlmProviderType.GEMINI -> parseGeminiResponse(response.body)
        }
    }

    /**
     * Prueba la clave BYOK y verifica que el modelo soporte tool-calling (plan.md §18.1).
     */
    fun testConnection(config: LlmConfig): ConnectionTestResult {
        val inicio = System.nanoTime()
        return try {
            val pingTool = BridgeToolCatalog.allTools.first { it.name == "ping" }
            val turn = generateTurn(
                config = config,
                systemPrompt = "Eres un asistente de diagnóstico. Si tienes herramientas disponibles, llama a la herramienta 'ping' con eco='byok_check'.",
                messages = listOf(LlmMessage.User("Ejecuta una comprobación rápida llamando a la herramienta ping.")),
                tools = listOf(pingTool),
            )
            val latencyMs = (System.nanoTime() - inicio) / 1_000_000.0
            val supportsTools = turn.toolCalls.any { it.name == "ping" }
            val msg = if (supportsTools) {
                "Conexión y tool-calling verificados (${"%.0f".format(latencyMs)} ms)"
            } else {
                "Conectado (${"%.0f".format(latencyMs)} ms), pero el modelo respondió sin invocar tool_calls."
            }
            ConnectionTestResult(
                ok = true,
                supportsToolCalling = supportsTools,
                latencyMs = latencyMs,
                message = msg,
            )
        } catch (e: Exception) {
            val latencyMs = (System.nanoTime() - inicio) / 1_000_000.0
            ConnectionTestResult(
                ok = false,
                supportsToolCalling = false,
                latencyMs = latencyMs,
                message = e.message ?: "Error desconocido probando conexión",
            )
        }
    }

    internal fun buildOpenAiRequest(
        config: LlmConfig,
        systemPrompt: String,
        messages: List<LlmMessage>,
        tools: List<ToolDefinition>,
    ): Triple<String, Map<String, String>, JSONObject> {
        val rawUrl = config.baseUrl.trim().ifEmpty { config.provider.defaultEndpoint }.trimEnd('/')
        val url = if (rawUrl.endsWith("/chat/completions")) rawUrl else "$rawUrl/chat/completions"
        val headers = mapOf(
            "Authorization" to "Bearer ${config.apiKey.trim()}",
            "Content-Type" to "application/json",
        )
        val msgArray = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            messages.forEach { msg ->
                when (msg) {
                    is LlmMessage.User -> put(JSONObject().put("role", "user").put("content", msg.text))
                    is LlmMessage.Assistant -> {
                        val obj = JSONObject().put("role", "assistant")
                        if (!msg.text.isNullOrBlank()) obj.put("content", msg.text) else obj.put("content", JSONObject.NULL)
                        if (msg.toolCalls.isNotEmpty()) {
                            val calls = JSONArray()
                            msg.toolCalls.forEach { call ->
                                calls.put(
                                    JSONObject()
                                        .put("id", call.id)
                                        .put("type", "function")
                                        .put(
                                            "function",
                                            JSONObject()
                                                .put("name", call.name)
                                                .put("arguments", call.arguments.toString()),
                                        ),
                                )
                            }
                            obj.put("tool_calls", calls)
                        }
                        put(obj)
                    }
                    is LlmMessage.ToolResult -> {
                        put(
                            JSONObject()
                                .put("role", "tool")
                                .put("tool_call_id", msg.toolCallId)
                                .put("content", msg.contentJson),
                        )
                    }
                }
            }
        }
        val body = JSONObject()
            .put("model", config.model.trim())
            .put("messages", msgArray)
        if (tools.isNotEmpty()) {
            val toolsArr = JSONArray()
            tools.forEach { tool ->
                toolsArr.put(
                    JSONObject()
                        .put("type", "function")
                        .put(
                            "function",
                            JSONObject()
                                .put("name", tool.name)
                                .put("description", tool.description)
                                .put("parameters", tool.parametersSchema),
                        ),
                )
            }
            body.put("tools", toolsArr)
            body.put("tool_choice", "auto")
        }
        return Triple(url, headers, body)
    }

    internal fun parseOpenAiResponse(body: String): LlmTurnResponse {
        val root = JSONObject(body)
        val choices = root.optJSONArray("choices")
            ?: throw LlmProviderException("Respuesta OpenAI sin choices")
        if (choices.length() == 0) throw LlmProviderException("Respuesta OpenAI vacía")
        val first = choices.getJSONObject(0)
        val message = first.optJSONObject("message")
            ?: throw LlmProviderException("Respuesta OpenAI sin message")
        val text = message.opt("content")?.takeIf { it != JSONObject.NULL }?.toString()
        val calls = mutableListOf<LlmToolCall>()
        val rawCalls = message.optJSONArray("tool_calls")
        if (rawCalls != null) {
            for (i in 0 until rawCalls.length()) {
                val item = rawCalls.getJSONObject(i)
                val fn = item.optJSONObject("function") ?: continue
                val id = item.optString("id", "call_$i")
                val name = fn.optString("name", "")
                if (name.isBlank()) continue
                val argsObj = when (val rawArgs = fn.opt("arguments")) {
                    is JSONObject -> rawArgs
                    is String -> runCatching { JSONObject(rawArgs.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                    else -> JSONObject()
                }
                calls.add(LlmToolCall(id = id, name = name, arguments = argsObj))
            }
        }
        return LlmTurnResponse(
            text = text,
            toolCalls = calls,
            finishReason = first.optString("finish_reason", ""),
            provider = LlmProviderType.OPENAI_COMPATIBLE,
        )
    }

    internal fun buildAnthropicRequest(
        config: LlmConfig,
        systemPrompt: String,
        messages: List<LlmMessage>,
        tools: List<ToolDefinition>,
    ): Triple<String, Map<String, String>, JSONObject> {
        val rawUrl = config.baseUrl.trim().ifEmpty { config.provider.defaultEndpoint }.trimEnd('/')
        val url = if (rawUrl.endsWith("/messages")) rawUrl else "$rawUrl/messages"
        val headers = mapOf(
            "x-api-key" to config.apiKey.trim(),
            "anthropic-version" to "2023-06-01",
            "Content-Type" to "application/json",
        )
        val msgArray = JSONArray()
        var idx = 0
        while (idx < messages.size) {
            when (val msg = messages[idx]) {
                is LlmMessage.User -> {
                    msgArray.put(JSONObject().put("role", "user").put("content", msg.text))
                    idx++
                }
                is LlmMessage.Assistant -> {
                    val blocks = JSONArray()
                    if (!msg.text.isNullOrBlank()) {
                        blocks.put(JSONObject().put("type", "text").put("text", msg.text))
                    }
                    msg.toolCalls.forEach { call ->
                        blocks.put(
                            JSONObject()
                                .put("type", "tool_use")
                                .put("id", call.id)
                                .put("name", call.name)
                                .put("input", call.arguments),
                        )
                    }
                    msgArray.put(JSONObject().put("role", "assistant").put("content", blocks))
                    idx++
                }
                is LlmMessage.ToolResult -> {
                    val resultBlocks = JSONArray()
                    while (idx < messages.size && messages[idx] is LlmMessage.ToolResult) {
                        val tr = messages[idx] as LlmMessage.ToolResult
                        resultBlocks.put(
                            JSONObject()
                                .put("type", "tool_result")
                                .put("tool_use_id", tr.toolCallId)
                                .put("content", tr.contentJson),
                        )
                        idx++
                    }
                    msgArray.put(JSONObject().put("role", "user").put("content", resultBlocks))
                }
            }
        }

        val body = JSONObject()
            .put("model", config.model.trim())
            .put("max_tokens", 4096)
            .put("system", systemPrompt)
            .put("messages", msgArray)
        if (tools.isNotEmpty()) {
            val toolsArr = JSONArray()
            tools.forEach { tool ->
                toolsArr.put(
                    JSONObject()
                        .put("name", tool.name)
                        .put("description", tool.description)
                        .put("input_schema", tool.parametersSchema),
                )
            }
            body.put("tools", toolsArr)
        }
        return Triple(url, headers, body)
    }

    internal fun parseAnthropicResponse(body: String): LlmTurnResponse {
        val root = JSONObject(body)
        val content = root.optJSONArray("content")
            ?: throw LlmProviderException("Respuesta Anthropic sin content")
        val textParts = mutableListOf<String>()
        val calls = mutableListOf<LlmToolCall>()
        for (i in 0 until content.length()) {
            val block = content.getJSONObject(i)
            when (block.optString("type")) {
                "text" -> {
                    val t = block.optString("text", "")
                    if (t.isNotBlank()) textParts.add(t)
                }
                "tool_use" -> {
                    val id = block.optString("id", "toolu_$i")
                    val name = block.optString("name", "")
                    val input = block.optJSONObject("input") ?: JSONObject()
                    if (name.isNotBlank()) calls.add(LlmToolCall(id = id, name = name, arguments = input))
                }
            }
        }
        return LlmTurnResponse(
            text = textParts.joinToString("\n").ifBlank { null },
            toolCalls = calls,
            finishReason = root.optString("stop_reason", ""),
            provider = LlmProviderType.ANTHROPIC,
        )
    }

    internal fun buildGeminiRequest(
        config: LlmConfig,
        systemPrompt: String,
        messages: List<LlmMessage>,
        tools: List<ToolDefinition>,
    ): Triple<String, Map<String, String>, JSONObject> {
        val base = config.baseUrl.trim().ifEmpty { config.provider.defaultEndpoint }.trimEnd('/')
        val model = config.model.trim().removePrefix("models/")
        val url = if (base.contains(":generateContent")) base else "$base/$model:generateContent"
        val headers = mapOf(
            "x-goog-api-key" to config.apiKey.trim(),
            "Content-Type" to "application/json",
        )
        val contents = JSONArray()
        var idx = 0
        while (idx < messages.size) {
            when (val msg = messages[idx]) {
                is LlmMessage.User -> {
                    contents.put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", msg.text))),
                    )
                    idx++
                }
                is LlmMessage.Assistant -> {
                    val parts = JSONArray()
                    if (!msg.text.isNullOrBlank()) {
                        parts.put(JSONObject().put("text", msg.text))
                    }
                    msg.toolCalls.forEach { call ->
                        parts.put(
                            JSONObject().put(
                                "functionCall",
                                JSONObject().put("name", call.name).put("args", call.arguments),
                            ),
                        )
                    }
                    contents.put(JSONObject().put("role", "model").put("parts", parts))
                    idx++
                }
                is LlmMessage.ToolResult -> {
                    val parts = JSONArray()
                    while (idx < messages.size && messages[idx] is LlmMessage.ToolResult) {
                        val tr = messages[idx] as LlmMessage.ToolResult
                        val respObj = runCatching { JSONObject(tr.contentJson) }
                            .getOrElse { JSONObject().put("result", tr.contentJson) }
                        parts.put(
                            JSONObject().put(
                                "functionResponse",
                                JSONObject().put("name", tr.toolName).put("response", respObj),
                            ),
                        )
                        idx++
                    }
                    contents.put(JSONObject().put("role", "user").put("parts", parts))
                }
            }
        }

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("contents", contents)
        if (tools.isNotEmpty()) {
            val decls = JSONArray()
            tools.forEach { tool ->
                val cleanedSchema = sanitizeGeminiSchema(tool.parametersSchema)
                decls.put(
                    JSONObject()
                        .put("name", tool.name)
                        .put("description", tool.description)
                        .put("parameters", cleanedSchema),
                )
            }
            body.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", decls)))
        }
        return Triple(url, headers, body)
    }

    private fun sanitizeGeminiSchema(schema: JSONObject): JSONObject {
        val copy = JSONObject(schema.toString())
        val props = copy.optJSONObject("properties")
        if (props != null && props.length() == 0) {
            copy.remove("properties")
            copy.remove("required")
        }
        return copy
    }

    internal fun parseGeminiResponse(body: String): LlmTurnResponse {
        val root = JSONObject(body)
        val candidates = root.optJSONArray("candidates")
            ?: throw LlmProviderException("Respuesta Gemini sin candidates")
        if (candidates.length() == 0) throw LlmProviderException("Respuesta Gemini vacía")
        val first = candidates.getJSONObject(0)
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val textParts = mutableListOf<String>()
        val calls = mutableListOf<LlmToolCall>()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            val text = part.optString("text", "")
            if (text.isNotBlank()) textParts.add(text)
            val fc = part.optJSONObject("functionCall")
            if (fc != null) {
                val name = fc.optString("name", "")
                if (name.isNotBlank()) {
                    val args = fc.optJSONObject("args") ?: JSONObject()
                    calls.add(LlmToolCall(id = "gem_${i}_$name", name = name, arguments = args))
                }
            }
        }
        return LlmTurnResponse(
            text = textParts.joinToString("\n").ifBlank { null },
            toolCalls = calls,
            finishReason = first.optString("finishReason", ""),
            provider = LlmProviderType.GEMINI,
        )
    }

    private fun extractProviderError(body: String): String {
        if (body.isBlank()) return "sin detalles"
        return runCatching {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
                ?: body.take(240)
        }.getOrElse { body.take(240) }
    }
}
