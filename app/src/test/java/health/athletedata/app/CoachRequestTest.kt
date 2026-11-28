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
    }
}
