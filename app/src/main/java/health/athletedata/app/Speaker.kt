package health.athletedata.app

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Liest Sätze mit der Stimme des Handys vor. Es geht nichts ins Netz, was die App nicht selbst schon hat. */
class Speaker(ctx: Context) {
    sealed interface State { data object Idle : State; data object Starting : State; class Speaking(val line: Int) : State; class Failed(val text: String) : State }
    private val app = ctx.applicationContext; private var tts: TextToSpeech? = null; private var ready = false; private var round = 0
    private val flow = MutableStateFlow<State>(State.Idle); val state: StateFlow<State> = flow

    fun say(lines: List<String>) {
        if (lines.isEmpty()) return; stop(); flow.value = State.Starting
        if (ready) { speak(lines); return }
        tts = TextToSpeech(app) { code -> android.os.Handler(android.os.Looper.getMainLooper()).post { if (code != TextToSpeech.SUCCESS) { fail(t("Auf deinem Handy ist keine Sprachausgabe eingerichtet.", "Your phone has no speech output set up.")) } else { ready = true; if (flow.value is State.Starting) speak(lines) } } }
    }
    private fun fail(text: String) { tts?.shutdown(); tts = null; ready = false; flow.value = State.Failed(text) }

    private fun speak(lines: List<String>) {
        val x = tts ?: return; val lang = x.setLanguage(I18n.locale)
        if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) { fail(t("Für Deutsch ist keine Stimme installiert. Du findest sie in den Android-Einstellungen unter „Sprachausgabe“.", "No English voice is installed. You'll find it in the Android settings under “Text-to-speech”.")); return }
        x.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()); val mine = ++round
        x.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            // Meldungen einer schon gestoppten Runde nicht mehr beachten
            private fun at(id: String?) = id?.split(":")?.takeIf { it.size == 2 && it[0] == "$mine" && mine == round }?.get(1)?.toIntOrNull()
            override fun onStart(id: String?) { at(id)?.let { flow.value = State.Speaking(it) } }
            override fun onDone(id: String?) { if (at(id) == lines.lastIndex) flow.value = State.Idle }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { if (at(id) != null) flow.value = State.Failed(t("Das Vorlesen hat nicht geklappt.", "Reading aloud did not work.")) }
        })
        lines.forEachIndexed { i, l -> x.speak(l, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$mine:$i") }
    }
    fun stop() { round++; tts?.stop(); flow.value = State.Idle }
    fun close() { stop(); tts?.shutdown(); tts = null; ready = false }
}
