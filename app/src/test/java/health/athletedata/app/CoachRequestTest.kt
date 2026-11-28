package health.athletedata.app

import com.anthropic.core.jsonMapper
import com.anthropic.models.beta.messages.BetaMessageParam
import health.athletedata.app.coach.CoachClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachRequestTest {
    @Test fun requestShape() {
        val c = CoachClient({ "sk-ant-test" }, { "sk_soma_test" })
        val p = c.params(listOf(BetaMessageParam.ofUser("Wie war meine Woche?")))
        val json = jsonMapper().readTree(jsonMapper().writeValueAsString(p._body()))
        println(json.toPrettyString().take(2500))
        println("betas: " + p._headers().values("anthropic-beta"))
        assertEquals("claude-opus-5-5", json["model"].asText())
        assertEquals("athletedata", json["mcp_servers"][0]["name"].asText())
        assertEquals("sk_soma_test", json["mcp_servers"][0]["authorization_token"].asText())
        assertEquals("mcp_toolset", json["tools"][0]["type"].asText())
        assertEquals(false, json["tools"][0]["default_config"]["enabled"].asBoolean())
        assertTrue(json["tools"][0]["configs"].has("get_readiness_today"))
        assertEquals("ephemeral", json["system"][0]["cache_control"]["type"].asText())
        assertEquals("default", json["fallbacks"].asText())
        assertTrue(p._headers().values("anthropic-beta").toString().contains("mcp-client-2025-11-20"))
        assertTrue(p._headers().values("anthropic-beta").toString().contains("compact-2026-01-12"))
        val edit = json["context_management"]["edits"][0]
        println("context_management: " + json["context_management"])
        assertEquals("compact_20260112", edit["type"].asText())
        assertEquals(80000, edit["trigger"]["value"].asInt())
        assertEquals("ephemeral", json["cache_control"]["type"].asText())
    }

    /** Verlauf muss nach Speichern + Laden exakt gleich sein (Denk-, MCP- und Zusammenfassungsblöcke unverändert). */
    @Test fun historyRoundTrip() {
        val raw = """
        [
          {"role":"user","content":"[Heute ist Sa, 28. Nov 2026, 19:10 Uhr]\nSoll ich heute hart trainieren?"},
          {"role":"assistant","content":[
            {"type":"compaction","content":"Zusammenfassung: Ziel Challenge Roth 2027 …"},
            {"type":"thinking","thinking":"","signature":"EqQBCgIYAhIM1gbcDa9GJwZA2b3hGgxBdjrkzLoky3dl1pkiMOYds"},
            {"type":"mcp_tool_use","id":"mcptoolu_01","name":"get_readiness_today","server_name":"athletedata","input":{}},
            {"type":"mcp_tool_result","tool_use_id":"mcptoolu_01","is_error":false,"content":[{"type":"text","text":"{\"readiness_score\":83}"}]},
            {"type":"text","text":"Ja, deine Bereitschaft liegt bei 83 %."}
          ]}
        ]
        """.trimIndent()
        val hist = health.athletedata.app.coach.CoachHistoryJson.read(raw)
        assertEquals(2, hist.size)
        val again = health.athletedata.app.coach.CoachHistoryJson.write(hist)
        val m = jsonMapper()
        println(again)
        assertEquals(m.readTree(raw), m.readTree(again))
        // Zweite Runde stabil
        assertEquals(again, health.athletedata.app.coach.CoachHistoryJson.write(health.athletedata.app.coach.CoachHistoryJson.read(again)))
    }
}
