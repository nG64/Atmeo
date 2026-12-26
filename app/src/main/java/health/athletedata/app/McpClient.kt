package health.athletedata.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class McpException(message: String) : Exception(message)

data class ToolInfo(val name: String, val description: String, val inputSchema: JSONObject?)

/**
 * Minimaler MCP-Client für den gehosteten athletedata-Server (Streamable HTTP, JSON-RPC 2.0).
 * Authentifizierung per API-Key (`Authorization: Bearer sk_soma_...`).
 */
class McpClient(
    private val apiKeyProvider: () -> String,
    private val endpoint: String = DEFAULT_ENDPOINT,
    private val sessionStore: SessionStore? = null,
    /** Im Demo-Modus gesetzt: Antworten kommen aus den eingebauten Beispieldaten, ohne Netz. */
    private val demo: () -> Demo? = { null },
) {
    /** Merkt sich die Server-Sitzung über App-Starts hinweg, damit nicht jedes Mal neu initialisiert wird. */
    interface SessionStore {
        /** Sitzungs-ID und Fingerabdruck ([ApiKey.fingerprint]) des Keys, mit dem sie geöffnet wurde. */
        fun load(): Pair<String, String>?
        fun save(sessionId: String?, apiKey: String?)
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://mcp.athletedata.health/mcp"
        private const val PROTOCOL_VERSION = "2025-06-18"
        private val JSON = "application/json".toMediaType()
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val ids = AtomicInteger(1)
    private val initLock = Mutex()
    @Volatile private var sessionId: String? = null
    @Volatile private var initialized = false
    @Volatile private var keyUsedForSession: String? = null

    fun reset() {
        sessionId = null
        initialized = false
        keyUsedForSession = null
        sessionStore?.save(null, null)
    }

    private suspend fun ensureInitialized() {
        val key = apiKeyProvider()
        if (key.isBlank()) throw McpException(t("Kein API-Key hinterlegt. Bitte in den Einstellungen eintragen.", "No API key set. Please enter it in the settings."))
        initLock.withLock {
            if (initialized && keyUsedForSession == key) return
            // Gespeicherte Sitzung wiederverwenden (spart zwei Anfragen beim Start).
            sessionStore?.load()?.let { (id, k) ->
                if (k == ApiKey.fingerprint(key)) {
                    sessionId = id
                    initialized = true
                    keyUsedForSession = key
                    return
                }
            }
            sessionId = null
            val params = JSONObject()
                .put("protocolVersion", PROTOCOL_VERSION)
                .put("capabilities", JSONObject())
                .put("clientInfo", JSONObject().put("name", "athletedata-android").put("version", "1.0"))
            rpc("initialize", params, allowReinit = false)
            notify("notifications/initialized")
            initialized = true
            keyUsedForSession = key
            sessionStore?.save(sessionId, key)
        }
    }

    suspend fun listTools(): List<ToolInfo> {
        demo()?.let { d -> return d.toolNames().map { ToolInfo(it, "", null) } }
        ensureInitialized()
        val out = mutableListOf<ToolInfo>()
        var cursor: String? = null
        do {
            val params = JSONObject()
            if (cursor != null) params.put("cursor", cursor)
            val result = rpc("tools/list", params)
            val arr = result.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                val n = t.optString("name").takeIf { it.isNotBlank() } ?: continue
                out += ToolInfo(n, t.optString("description"), t.optJSONObject("inputSchema"))
            }
            cursor = result.optString("nextCursor").takeIf { it.isNotBlank() }
        } while (cursor != null)
        return out.sortedBy { it.name }
    }

    /** Ruft ein Tool auf und liefert den Text-Inhalt (meist JSON) zurück. */
    suspend fun callToolText(name: String, args: JSONObject = JSONObject()): String {
        demo()?.let { d -> return withContext(Dispatchers.IO) { kotlinx.coroutines.delay(150); d.respond(name, args) } }
        ensureInitialized()
        val result = rpc("tools/call", JSONObject().put("name", name).put("arguments", args))
        val content = result.optJSONArray("content") ?: JSONArray()
        val text = buildString {
            for (i in 0 until content.length()) {
                val c = content.optJSONObject(i) ?: continue
                if (c.optString("type") == "text") {
                    if (isNotEmpty()) append("\n")
                    append(c.optString("text"))
                }
            }
        }.ifEmpty { result.optJSONObject("structuredContent")?.toString() ?: result.toString() }
        if (result.optBoolean("isError", false)) throw McpException(text)
        return text
    }

    /** Ruft ein Tool auf und parst die Antwort als JSON-Objekt. Vom Server gekürzte Listen werden vollständig nachgeladen (siehe [Whole]). */
    suspend fun callTool(name: String, args: JSONObject = JSONObject()): JSONObject = Whole.complete(name, args, callOnce(name, args)) { callOnce(name, it) }
        .also { if (name == "garmin_get_activities" || name == "get_activity_detail") Tracks.note(it) }

    private suspend fun callOnce(name: String, args: JSONObject): JSONObject {
        val text = callToolText(name, args)
        return when (val v = runCatching { JSONTokener(text).nextValue() }.getOrNull()) {
            is JSONObject -> v
            is JSONArray -> JSONObject().put("items", v)
            else -> JSONObject().put("text", text)
        }
    }

    private suspend fun notify(method: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("jsonrpc", "2.0").put("method", method)
        http.newCall(buildRequest(body)).execute().close()
    }

    private suspend fun rpc(method: String, params: JSONObject, allowReinit: Boolean = true): JSONObject {
        val id = ids.getAndIncrement()
        val body = JSONObject().put("jsonrpc", "2.0").put("id", id).put("method", method).put("params", params)
        val (code, message) = withContext(Dispatchers.IO) {
            http.newCall(buildRequest(body)).execute().use { resp ->
                resp.header("Mcp-Session-Id")?.let { sessionId = it }
                resp.code to if (resp.isSuccessful) parseResponse(resp, id) else resp.body?.string().orEmpty()
            }
        }
        if ((code == 404 || code == 400) && allowReinit && sessionId != null) {
            // Session abgelaufen – neu initialisieren und einmal wiederholen.
            reset()
            ensureInitialized()
            return rpc(method, params, allowReinit = false)
        }
        if (code == 401 || code == 403) throw McpException(t("Nicht autorisiert ($code). Bitte API-Key prüfen.", "Not authorised ($code). Please check your API key."))
        if (code !in 200..299) throw McpException(t("Serverfehler $code: ${(message as String).take(300)}", "Server error $code: ${(message as String).take(300)}"))
        val msg = message as JSONObject
        msg.optJSONObject("error")?.let { throw McpException(it.optString("message", it.toString())) }
        return msg.optJSONObject("result") ?: JSONObject()
    }

    private fun buildRequest(body: JSONObject): Request {
        val b = Request.Builder()
            .url(endpoint)
            .post(body.toString().toRequestBody(JSON))
            .header("Accept", "application/json, text/event-stream")
            .header("Authorization", "Bearer ${apiKeyProvider().trim()}")
        sessionId?.let { b.header("Mcp-Session-Id", it) }
        if (initialized) b.header("MCP-Protocol-Version", PROTOCOL_VERSION)
        return b.build()
    }

    private fun parseResponse(resp: Response, id: Int): JSONObject {
        val type = resp.header("Content-Type").orEmpty()
        val body = resp.body ?: throw McpException(t("Leere Antwort", "Empty response"))
        if (!type.contains("text/event-stream")) {
            return JSONObject(body.string())
        }
        // SSE: Events lesen, bis die Antwort mit passender ID kommt.
        val source = body.source()
        val data = StringBuilder()
        while (true) {
            val line = source.readUtf8Line() ?: break
            when {
                line.startsWith("data:") -> data.append(line.removePrefix("data:").trimStart()).append('\n')
                line.isEmpty() && data.isNotEmpty() -> {
                    val obj = runCatching { JSONObject(data.toString()) }.getOrNull()
                    data.clear()
                    if (obj != null && obj.optInt("id", -1) == id) return obj
                }
            }
        }
        if (data.isNotEmpty()) runCatching { JSONObject(data.toString()) }.getOrNull()?.let { return it }
        throw McpException(t("Keine Antwort im Event-Stream erhalten", "No response received in the event stream"))
    }
}
