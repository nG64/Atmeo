package health.athletedata.app

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

sealed interface Load<out T> {
    data object Idle : Load<Nothing>
    data object Loading : Load<Nothing>
    data class Error(val message: String) : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
}

data class ToolsData(val tools: List<ToolInfo>, val connected: Set<String>)

data class TodayData(
    val readiness: JSONObject?,
    val pmc: JSONObject?,
    val sleep: JSONObject?,
    val errors: List<String>,
    /** Antwort von get_activity_detail(date = heute): alle Einheiten des Tages. */
    val activities: JSONObject? = null,
    /** Antwort von get_planned_workouts für heute. */
    val plan: JSONObject? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("athletedata", Context.MODE_PRIVATE)

    val apiKey = MutableStateFlow(prefs.getString("api_key", "").orEmpty())
    val client = McpClient({ apiKey.value })

    private val _today = MutableStateFlow<Load<TodayData>>(Load.Idle)
    val today: StateFlow<Load<TodayData>> = _today

    private val _sleep = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val sleep: StateFlow<Load<JSONObject>> = _sleep
    val sleepDays = MutableStateFlow(7)

    private val _training = MutableStateFlow<Load<JSONObject>>(Load.Idle)
    val training: StateFlow<Load<JSONObject>> = _training
    val trainingDays = MutableStateFlow(28)

    private val _tools = MutableStateFlow<Load<ToolsData>>(Load.Idle)
    val tools: StateFlow<Load<ToolsData>> = _tools

    private val _toolResult = MutableStateFlow<Load<String>>(Load.Idle)
    val toolResult: StateFlow<Load<String>> = _toolResult

    fun saveApiKey(key: String) {
        prefs.edit().putString("api_key", key.trim()).apply()
        apiKey.value = key.trim()
        client.reset()
        _today.value = Load.Idle
        _sleep.value = Load.Idle
        _training.value = Load.Idle
        _tools.value = Load.Idle
    }

    private fun errMsg(t: Throwable) = t.message ?: t.javaClass.simpleName

    fun loadToday(force: Boolean = false) {
        if (!force && _today.value is Load.Ok) return
        _today.value = Load.Loading
        viewModelScope.launch {
            val r = async { runCatching { client.callTool("get_readiness_today") } }
            val p = async { runCatching { client.callTool("get_pmc_status") } }
            val sl = async { runCatching { client.callTool("get_sleep", JSONObject().put("days", 1)) } }
            val day = java.time.LocalDate.now().toString()
            val act = async { runCatching { client.callTool("get_activity_detail", JSONObject().put("date", day)) } }
            val plan = async {
                runCatching { client.callTool("get_planned_workouts", JSONObject().put("start_date", day).put("end_date", day)) }
            }
            val rr = r.await()
            val pr = p.await()
            val lastNight = sl.await().getOrNull()?.optJSONArray("nights")?.optJSONObject(0)
            if (rr.isFailure && pr.isFailure) {
                _today.value = Load.Error(errMsg(rr.exceptionOrNull()!!))
            } else {
                _today.value = Load.Ok(
                    TodayData(
                        rr.getOrNull(), pr.getOrNull(), lastNight,
                        listOfNotNull(rr.exceptionOrNull()?.let(::errMsg), pr.exceptionOrNull()?.let(::errMsg)),
                        activities = act.await().getOrNull(),
                        plan = plan.await().getOrNull(),
                    )
                )
            }
        }
    }

    fun loadSleep(days: Int = sleepDays.value, force: Boolean = false) {
        if (!force && days == sleepDays.value && _sleep.value is Load.Ok) return
        sleepDays.value = days
        _sleep.value = Load.Loading
        viewModelScope.launch {
            _sleep.value = runCatching { client.callTool("get_sleep", JSONObject().put("days", days)) }
                .fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    fun loadTraining(days: Int = trainingDays.value, force: Boolean = false) {
        if (!force && days == trainingDays.value && _training.value is Load.Ok) return
        trainingDays.value = days
        _training.value = Load.Loading
        viewModelScope.launch {
            _training.value = runCatching { client.callTool("get_analytics_summary", JSONObject().put("days", days)) }
                .fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    fun loadTools(force: Boolean = false) {
        if (!force && _tools.value is Load.Ok) return
        _tools.value = Load.Loading
        viewModelScope.launch {
            _tools.value = runCatching {
                val list = client.listTools()
                val connected = runCatching {
                    ToolCatalog.parseConnected(client.callToolText("athletedata_subscription_status"))
                }.getOrDefault(emptySet())
                ToolsData(list, connected)
            }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    fun runTool(name: String, argsJson: String) {
        _toolResult.value = Load.Loading
        viewModelScope.launch {
            _toolResult.value = runCatching {
                val args = if (argsJson.isBlank()) JSONObject() else JSONObject(argsJson)
                prettyJson(client.callToolText(name, args))
            }.fold({ Load.Ok(it) }, { Load.Error(errMsg(it)) })
        }
    }

    fun clearToolResult() { _toolResult.value = Load.Idle }
}

fun prettyJson(text: String): String = runCatching {
    when (val v = org.json.JSONTokener(text).nextValue()) {
        is JSONObject -> v.toString(2)
        is org.json.JSONArray -> v.toString(2)
        else -> text
    }
}.getOrDefault(text)
