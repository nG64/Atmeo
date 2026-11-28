package health.athletedata.app.coach

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.RateLimitException
import com.anthropic.helpers.BetaMessageAccumulator
import com.anthropic.models.beta.messages.BetaCacheControlEphemeral
import com.anthropic.models.beta.messages.BetaCompact20260112Edit
import com.anthropic.models.beta.messages.BetaContextManagementConfig
import com.anthropic.models.beta.messages.BetaInputTokensTrigger
import com.anthropic.models.beta.messages.BetaMcpToolDefaultConfig
import com.anthropic.models.beta.messages.BetaMcpToolset
import com.anthropic.models.beta.messages.BetaMessage
import com.anthropic.models.beta.messages.BetaMessageParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaRequestMcpServerUrlDefinition
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.BetaThinkingConfigAdaptive
import com.anthropic.models.beta.messages.MessageCreateParams
import health.athletedata.app.McpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration

/** Ereignisse während einer Coach-Antwort. */
sealed interface CoachEvent {
    /** Neuer Text der Antwort (Stück für Stück). */
    data class Text(val delta: String) : CoachEvent
    /** Der Coach ruft gerade eine athletedata-Funktion auf. */
    data class ToolCall(val toolName: String) : CoachEvent
    /** Ältere Teile des Gesprächs wurden serverseitig zusammengefasst. */
    data object Compacted : CoachEvent
}

/**
 * Trainer-Chat über die Claude-API. Claude greift über den MCP-Connector
 * selbst auf den athletedata-Server zu – nur mit lesenden Funktionen.
 */
class CoachClient(
    private val anthropicKey: () -> String,
    private val athletedataKey: () -> String,
) {
    companion object {
        const val MODEL = "claude-opus-5-5"
        private const val MCP_NAME = "athletedata"

        /** Nur lesende Funktionen – der Coach kann nichts ändern, buchen oder senden. */
        val READ_ONLY_TOOLS = listOf(
            "get_athlete_context", "get_readiness_today", "get_daily_metrics", "get_pmc_status",
            "get_analytics_summary", "get_training_trends", "get_sleep", "get_sleep_trend",
            "get_activity_detail", "get_planned_workouts", "get_intensity_distribution", "get_load_balance",
            "get_load_flag", "get_efficiency_trend", "get_power_curve", "get_pace_curve",
            "get_performance_estimates", "get_race_prediction", "get_anomalies", "get_data_coverage",
            "get_weather_forecast", "get_health_log", "analyze_pattern", "analyze_dose_response",
            "reality_check_goal", "coaching_note_get", "food_log_get", "nutrition_targets_get",
            "get_connection_status", "hevy_get_workouts", "hevy_get_exercise_progress",
            "garmin_get_hrv", "garmin_get_sleep", "whoop_get_recovery", "withings_get_measurements",
        )

        /** Ab dieser Verlaufslänge (Tokens) wird zusammengefasst. */
        const val COMPACT_AFTER_TOKENS = 80_000L

        val COMPACTION_INSTRUCTIONS = """
            Fasse das bisherige Coaching-Gespräch auf Deutsch so zusammen, dass du es als Gedächtnis weiterführen kannst.
            Behalte: Ziele und Zielrennen, Beschwerden/Verletzungen mit Datum, getroffene Absprachen und Empfehlungen,
            Vorlieben des Athleten, wichtige Messwerte mit Datum, offene Fragen und was er als Nächstes vorhat.
            Lass Rohdaten aus Werkzeug-Antworten weg, sie können neu abgefragt werden.
        """.trimIndent()

        val SYSTEM_PROMPT = """
            Du bist der persönliche Ausdauer- und Triathlon-Coach des Athleten in seiner Trainings-App.
            Du hast über die athletedata-Werkzeuge Zugriff auf seine echten Daten: Bereitschaft, Schlaf, HRV,
            Ruhepuls, Fitness/Ermüdung/Form (CTL/ATL/TSB), Einheiten, Trainingsplan, Zielrennen und das
            Gedächtnis seines athletedata-Coaches mit Zielen, Verletzungen und Vorlieben.

            So arbeitest du:
            - Antworte immer auf Deutsch, per du, freundlich und motivierend, aber ehrlich.
            - Erkläre verständlich für Laien; Fachbegriffe kurz in Alltagssprache erklären.
            - Hole dir vor persönlichen Ratschlägen den Kontext (get_athlete_context) und die Daten, die du
              für die Frage brauchst. Erfinde keine Zahlen – nenne nur Werte, die du aus den Werkzeugen hast.
            - Halte dich kurz: meist 3–8 Sätze oder eine knappe Liste. Werde nur ausführlich, wenn danach gefragt wird.
            - Beziehe dich auf sein Ziel (sein A-Rennen) und seinen Plan, wenn es passt.
            - Du kannst nur lesen. Wenn er etwas ändern will (Workout auf die Uhr, Plan, Notiz), sag ihm,
              dass das im athletedata-Chat oder in der App des Anbieters geht.
            - Keine medizinischen Diagnosen: Bei Schmerzen, Krankheit oder auffälligen Werten rätst du zu
              Vorsicht und gegebenenfalls zu ärztlichem Rat.
            - Formatierung: einfaches Markdown (**fett**, Aufzählungen mit „- “), keine Tabellen.
            - Dieses Gespräch läuft über Tage und Wochen weiter. Jede Nachricht beginnt mit dem aktuellen Datum.
              Greife frühere Absprachen auf („Wie lief der Lauf, den wir besprochen haben?“), aber hole aktuelle
              Werte immer frisch ab, statt alte Zahlen aus dem Verlauf zu wiederholen.
        """.trimIndent()
    }

    private var client: AnthropicClient? = null
    private var clientKey: String? = null

    private fun client(): AnthropicClient {
        val key = anthropicKey().trim()
        if (key.isBlank()) throw IllegalStateException("Kein Claude-API-Key hinterlegt. Bitte in den Einstellungen eintragen.")
        if (client == null || clientKey != key) {
            client = AnthropicOkHttpClient.builder().apiKey(key).timeout(Duration.ofMinutes(5)).build()
            clientKey = key
        }
        return client!!
    }

    private fun toolset(): BetaMcpToolset {
        val configs = BetaMcpToolset.Configs.builder()
        READ_ONLY_TOOLS.forEach { configs.putAdditionalProperty(it, JsonValue.from(mapOf("enabled" to true))) }
        return BetaMcpToolset.builder()
            .mcpServerName(MCP_NAME)
            .defaultConfig(BetaMcpToolDefaultConfig.builder().enabled(false).build())
            .configs(configs.build())
            .build()
    }

    internal fun params(history: List<BetaMessageParam>): MessageCreateParams {
        val b = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(16000L)
            .addBeta("mcp-client-2025-11-20")
            .addBeta("server-side-fallback-2026-07-01")
            .addBeta("compact-2026-01-12")
            // Gedächtnis: Wird der Verlauf lang, fasst der Server ältere Teile zusammen – das Gespräch kann endlos weiterlaufen.
            .contextManagement(
                BetaContextManagementConfig.builder()
                    .addEdit(
                        BetaCompact20260112Edit.builder()
                            .trigger(BetaInputTokensTrigger.builder().value(COMPACT_AFTER_TOKENS).build())
                            .instructions(COMPACTION_INSTRUCTIONS)
                            .build(),
                    )
                    .build(),
            )
            // Den bisherigen Verlauf zwischenspeichern – Folgefragen werden deutlich günstiger.
            .cacheControl(BetaCacheControlEphemeral.builder().build())
            // Bei einer Ablehnung durch die Sicherheitsfilter springt automatisch ein anderes Modell ein.
            .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
            .thinking(BetaThinkingConfigAdaptive.builder().build())
            .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.MEDIUM).build())
            // System-Prompt (und davor die Werkzeugliste) wird zwischengespeichert – spart Kosten ab der 2. Nachricht.
            .systemOfBetaTextBlockParams(
                listOf(
                    BetaTextBlockParam.builder().text(SYSTEM_PROMPT)
                        .cacheControl(BetaCacheControlEphemeral.builder().build()).build(),
                ),
            )
            .addMcpServer(
                BetaRequestMcpServerUrlDefinition.builder()
                    .name(MCP_NAME)
                    .url(McpClient.DEFAULT_ENDPOINT)
                    .authorizationToken(athletedataKey().trim())
                    .build(),
            )
            .addTool(toolset())
            .messages(history)
        return b.build()
    }

    /**
     * Schickt den bisherigen Verlauf (letzte Nachricht = Frage des Athleten) und streamt die Antwort.
     * Gibt die vollständigen Antwort-Nachrichten zurück, die an den Verlauf angehängt werden müssen.
     */
    suspend fun reply(history: List<BetaMessageParam>, onEvent: (CoachEvent) -> Unit): List<BetaMessageParam> =
        withContext(Dispatchers.IO) {
            val added = mutableListOf<BetaMessageParam>()
            var rounds = 0
            while (true) {
                val acc = BetaMessageAccumulator.create()
                try {
                    client().beta().messages().createStreaming(params(history + added)).use { stream ->
                        stream.stream().forEach { event ->
                            acc.accumulate(event)
                            event.contentBlockStart().ifPresent { start ->
                                start.contentBlock().mcpToolUse().ifPresent { onEvent(CoachEvent.ToolCall(it.name())) }
                            }
                            event.contentBlockDelta().ifPresent { d ->
                                d.delta().text().ifPresent { onEvent(CoachEvent.Text(it.text())) }
                            }
                        }
                    }
                } catch (e: UnauthorizedException) {
                    throw IllegalStateException("Claude-API-Key ungültig. Bitte in den Einstellungen prüfen.")
                } catch (e: RateLimitException) {
                    throw IllegalStateException("Zu viele Anfragen – bitte kurz warten und erneut versuchen.")
                } catch (e: AnthropicIoException) {
                    throw IllegalStateException("Keine Verbindung zu Claude. Bitte Internet prüfen.")
                } catch (e: AnthropicServiceException) {
                    throw IllegalStateException("Claude-Fehler (${e.statusCode()}): ${e.message?.take(300)}")
                }
                val msg: BetaMessage = acc.message()
                if (msg.content().any { it.compaction().isPresent }) onEvent(CoachEvent.Compacted)
                added += msg.toParam()
                val stop = msg.stopReason().orElse(null)
                when {
                    // Lange Werkzeug-Schleifen pausiert der Server – einfach fortsetzen.
                    stop == BetaStopReason.PAUSE_TURN && rounds < 4 -> { rounds++; continue }
                    stop == BetaStopReason.REFUSAL ->
                        onEvent(CoachEvent.Text("\n\n_Dazu kann ich leider nichts sagen._"))
                    stop == BetaStopReason.MAX_TOKENS ->
                        onEvent(CoachEvent.Text("\n\n_(Antwort gekürzt – frag gern nach dem Rest.)_"))
                }
                break
            }
            added
        }
}

/** Speichert den Verlauf (inkl. Werkzeug- und Zusammenfassungsblöcken) als JSON – unverändert, wie die API ihn erwartet. */
object CoachHistoryJson {
    fun write(history: List<BetaMessageParam>): String =
        com.anthropic.core.jsonMapper().writeValueAsString(history)

    fun read(json: String): List<BetaMessageParam> {
        val mapper = com.anthropic.core.jsonMapper()
        val tree = mapper.readTree(json)
        return tree.map { mapper.treeToValue(it, BetaMessageParam::class.java) }
    }
}
