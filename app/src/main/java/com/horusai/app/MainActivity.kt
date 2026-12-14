package com.horusai.app

import android.os.Bundle
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.os.Build
import android.media.AudioManager
import android.content.ComponentName
import android.speech.RecognitionService
import android.os.Handler
import android.os.Looper
import android.content.pm.PackageManager
import android.Manifest
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.rotate
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

private val Gold = Color(0xFFF5B942)
private val Navy = Color(0xFF101426)
private val Panel = Color(0xFF171C33)
private val Panel2 = Color(0xFF222844)
private val Ink = Color(0xFFEDEFF7)
private val Red = Color(0xFFFF8A80)
private val Green = Color(0xFF7BD88F)

private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
private fun fmtTime(ms: Long) = if (ms > 0L) timeFmt.format(Date(ms)) else ""
private fun fmtThink(ms: Long) = when {
    ms <= 0L -> ""; ms < 1000L -> "${ms}ms"; else -> "${"%.1f".format(ms / 1000.0)}s"
}
private fun fmtTokens(used: Int, limit: Int): String {
    val usedK = if (used >= 1000) "${used / 1000}k" else "$used"
    return if (limit > 0) {
        val limK = if (limit >= 1000) "${limit / 1000}k" else "$limit"
        val pct = (used * 100L / limit).toInt().coerceIn(0, 100)
        "$usedK / $limK — $pct%"
    } else "≈ $usedK tokens"
}

// Global TTS state
private var ttsEngine: TextToSpeech? = null
private var ttsReady = false
private var ttsSpeakingId = mutableStateOf<Msg?>(null)  // message being spoken (compared by identity)

private fun vec(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
        .build()

private val CopyIcon: ImageVector by lazy {
    vec("Copy", "M16,1L4,1c-1.1,0 -2,0.9 -2,2l0,14l2,0L4,3l12,0L16,1zM19,5L8,5c-1.1,0 -2,0.9 -2,2l0,14c0,1.1 0.9,2 2,2l11,0c1.1,0 2,-0.9 2,-2L21,7c0,-1.1 -0.9,-2 -2,-2zM19,21L8,21L8,7l11,0l0,14z")
}
private val MicIcon: ImageVector by lazy {
    vec("Mic", "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11L5,11c0,3.41 2.72,6.23 6,6.72L11,21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z")
}
private val WaveIcon: ImageVector by lazy {
    vec("Wave", "M7,18h2L9,6L7,6v12zM11,22h2L13,2h-2v20zM3,14h2v-4L3,10v4zM15,18h2L17,6h-2v12zM19,10v4h2v-4h-2z")
}
private val StopIcon: ImageVector by lazy { vec("Stop", "M6,6h12v12H6z") }
private val PauseIcon: ImageVector by lazy {
    vec("Pause", "M6,19h4L10,5L6,5v14zM14,5v14h4L18,5h-4z")
}
private var ttsProgress = mutableStateOf(0f)             // 0..1

object LangPrefs {
    @Volatile var replyNow: String = "auto"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("horus_lang", Context.MODE_PRIVATE)
    fun ui(ctx: Context): String = sp(ctx).getString("ui", "") ?: ""
    fun tts(ctx: Context): String = sp(ctx).getString("tts", "auto") ?: "auto"
    fun reply(ctx: Context): String = sp(ctx).getString("reply", "auto") ?: "auto"
    fun voiceIn(ctx: Context): String = sp(ctx).getString("voicein", "auto") ?: "auto"
    fun setVoiceIn(ctx: Context, v: String) { sp(ctx).edit().putString("voicein", v).apply() }
    fun voice(ctx: Context): String = sp(ctx).getString("voice", "") ?: ""
    fun setVoice(ctx: Context, v: String) { sp(ctx).edit().putString("voice", v).apply() }
    fun setUi(ctx: Context, v: String) { sp(ctx).edit().putString("ui", v).apply() }
    fun setTts(ctx: Context, v: String) { sp(ctx).edit().putString("tts", v).apply() }
    fun setReply(ctx: Context, v: String) { sp(ctx).edit().putString("reply", v).apply(); replyNow = v }
    fun wrap(ctx: Context): Context {
        val u = ui(ctx)
        if (u.isBlank()) return ctx
        val conf = Configuration(ctx.resources.configuration)
        conf.setLocale(Locale(u))
        return ctx.createConfigurationContext(conf)
    }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

class Dictation(private val ctx: Context) {
    private var rec: SpeechRecognizer? = null
    private var active = false
    private var committed = ""
    private var lang = ""
    private var noMatch = 0
    private var timeouts = 0
    private var busy = 0
    private val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val muted = ArrayList<Int>()
    var onUpdate: (String) -> Unit = {}
    var onEnd: (Int) -> Unit = {}

    private fun join(a: String, b: String) = if (a.isBlank()) b else if (b.isBlank()) a else a.trimEnd() + " " + b

    private fun service(): ComponentName? = try {
        ctx.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
            .firstOrNull { it.serviceInfo.packageName == "com.google.android.googlequicksearchbox" }
            ?.let { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
    } catch (e: Exception) { null }

    fun debugInfo(): String = "svc=" + (service()?.packageName ?: "default") + ", avail=" + SpeechRecognizer.isRecognitionAvailable(ctx)

    fun micBusy(): Boolean = try {
        Build.VERSION.SDK_INT >= 24 && am.activeRecordingConfigurations.isNotEmpty()
    } catch (e: Exception) { false }

    private fun muteBeep() {
        for (st in intArrayOf(AudioManager.STREAM_MUSIC, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM)) {
            try {
                if (!am.isStreamMute(st)) { am.adjustStreamVolume(st, AudioManager.ADJUST_MUTE, 0); muted.add(st) }
            } catch (e: Exception) {}
        }
    }

    private fun unmuteBeep() {
        for (st in muted) { try { am.adjustStreamVolume(st, AudioManager.ADJUST_UNMUTE, 0) } catch (e: Exception) {} }
        muted.clear()
    }

    fun start(langCode: String): Boolean {
        if (service() == null && !SpeechRecognizer.isRecognitionAvailable(ctx)) return false
        lang = langCode
        committed = ""
        noMatch = 0; timeouts = 0; busy = 0
        active = true
        muteBeep()
        listen()
        return true
    }

    private fun fail(code: Int) {
        active = false
        rec?.destroy()
        rec = null
        unmuteBeep()
        onEnd(code)
    }

    private fun listen() {
        rec?.destroy()
        val comp = service()
        val r = if (comp != null) SpeechRecognizer.createSpeechRecognizer(ctx, comp) else SpeechRecognizer.createSpeechRecognizer(ctx)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, p: Bundle?) {}
            override fun onPartialResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                if (active && t.isNotBlank()) { noMatch = 0; timeouts = 0; busy = 0; onUpdate(join(committed, t)) }
            }
            override fun onResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (!active) return
                if (t.isNotBlank()) { noMatch = 0; timeouts = 0; busy = 0 }
                committed = join(committed, t)
                onUpdate(committed)
                restart()
            }
            override fun onError(e: Int) {
                if (!active) return
                when (e) {
                    SpeechRecognizer.ERROR_NO_MATCH -> { noMatch++; if (noMatch >= 3) fail(100) else restart() }
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { timeouts++; if (timeouts >= 3) fail(101) else restart() }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> { busy++; if (busy >= 3) fail(8) else restart() }
                    else -> fail(e)
                }
            }
        })
        rec = r
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        if (lang.isNotBlank()) {
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        } else {
            i.putExtra("android.speech.extra.ENABLE_LANGUAGE_DETECTION", true)
            i.putStringArrayListExtra("android.speech.extra.LANGUAGE_DETECTION_ALLOWED_LANGUAGES", arrayListOf("ru-RU", "uk-UA", "en-US"))
            i.putExtra("android.speech.extra.ENABLE_LANGUAGE_SWITCH", "balanced")
        }
        r.startListening(i)
    }

    private fun restart() {
        Handler(Looper.getMainLooper()).postDelayed({ if (active) listen() }, 250)
    }

    fun stop() {
        active = false
        rec?.destroy()
        rec = null
        unmuteBeep()
    }
}

fun dictErrText(ctx: Context, code: Int, info: String): String {
    val vn = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Exception) { "?" }
    return ctx.getString(dictErrRes(code)) + "\n[" + code + "] Horus " + vn + ", Android " + Build.VERSION.SDK_INT + ", " + Build.MANUFACTURER + " " + Build.MODEL + ", " + info
}

fun dictErrRes(code: Int): Int = when (code) {
    1, 2 -> R.string.err_network
    3 -> R.string.err_audio
    4, 11 -> R.string.err_server
    8 -> R.string.err_mic_busy
    9 -> R.string.err_no_perm
    10 -> R.string.err_too_many
    12 -> R.string.err_lang_unsupported
    13 -> R.string.err_lang_unavailable
    100 -> R.string.err_no_match
    101 -> R.string.err_no_speech
    103 -> R.string.err_no_service
    else -> R.string.err_other
}

fun detectLang(t: String): String {
    if (t.any { it in "іїєґІЇЄҐ" }) return "uk"
    val cyr = t.count { it in '\u0400'..'\u04FF' }
    val lat = t.count { it in 'A'..'Z' || it in 'a'..'z' }
    return if (cyr > lat) "ru" else "en"
}

fun speechText(t: String): String {
    var s = t
    s = s.replace(Regex("```[\\s\\S]*?```"), " ")
    s = s.replace(Regex("\\[([^\\]]*)]\\([^)]*\\)"), "$1")
    s = s.replace(Regex("https?://\\S+"), " ")
    s = s.replace(Regex("(?m)^\\s*[-•*]\\s+"), "")
    s = s.replace(Regex("[`*_#>~|\\[\\]{}<>\\\\]"), " ")
    s = s.replace(Regex("([^.!?:;,])[ \\t]*\\n+[ \\t]*"), "$1. ")
    s = s.replace(Regex("\\s+"), " ").trim()
    return s
}

private var ttsChunkCount = 1

fun ttsChunksOf(text: String): List<String> {
    val parts = Regex("(?<=[.!?…])\\s+").split(text).filter { it.isNotBlank() }
    val out = ArrayList<String>()
    var cur = ""
    for (p in parts) {
        if (cur.isNotEmpty() && cur.length + p.length > 220) { out.add(cur); cur = p } else cur = if (cur.isEmpty()) p else "$cur $p"
    }
    if (cur.isNotEmpty()) out.add(cur)
    return out.flatMap { c -> if (c.length <= 3500) listOf(c) else c.chunked(3500) }.ifEmpty { listOf(text) }
}

fun startTts(ctx: Context, m: Msg, from: Int) {
    val eng = ttsEngine ?: return
    if (!ttsReady) return
    val text = speechText(m.text)
    if (text.isBlank()) return
    val chunks = ttsChunksOf(text)
    ttsChunkCount = chunks.size
    val start = from.coerceIn(0, chunks.size - 1)
    eng.stop()
    val lc = LangPrefs.tts(ctx).let { if (it == "auto") detectLang(text) else it }
    val r = eng.setLanguage(Locale(lc))
    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
        eng.setLanguage(Locale.getDefault())
        Toast.makeText(ctx, ctx.getString(R.string.tts_no_voice), Toast.LENGTH_LONG).show()
    } else {
        val vn = LangPrefs.voice(ctx)
        if (vn.isNotBlank()) {
            runCatching { eng.voices?.firstOrNull { it.name == vn && it.locale.language == lc } }.getOrNull()?.let { eng.voice = it }
        }
    }
    ttsSpeakingId.value = m
    ttsProgress.value = start.toFloat() / chunks.size
    val key = System.identityHashCode(m)
    eng.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
        override fun onStart(id: String?) {
            val i = id?.substringAfterLast(':')?.toIntOrNull() ?: return
            ttsProgress.value = i.toFloat() / chunks.size
        }
        override fun onDone(id: String?) {
            val i = id?.substringAfterLast(':')?.toIntOrNull() ?: return
            if (i >= chunks.size - 1) { ttsSpeakingId.value = null; ttsProgress.value = 0f }
        }
        @Deprecated("Deprecated in Java")
        override fun onError(id: String?) { ttsSpeakingId.value = null }
    })
    for (i in start until chunks.size) {
        eng.speak(chunks[i], if (i == start) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$key:$i")
    }
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LangPrefs.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        LangPrefs.replyNow = LangPrefs.reply(this)
        val st = AppState(applicationContext)
        // Init TTS
        ttsEngine = TextToSpeech(this) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
        setContent { HorusTheme { App(st) } }
    }

    override fun onDestroy() {
        ttsEngine?.shutdown(); ttsEngine = null; super.onDestroy()
    }
}

@Composable
fun HorusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold, onPrimary = Navy,
            background = Navy, onBackground = Ink,
            surface = Panel, onSurface = Ink,
            surfaceVariant = Panel2, onSurfaceVariant = Ink,
            secondaryContainer = Panel2, onSecondaryContainer = Ink,
            errorContainer = Color(0xFF5C1F28), onErrorContainer = Color(0xFFFFDAD9)
        ), content = content
    )
}

@Composable
fun App(st: AppState) {
    val lctx = LocalContext.current
    var needLang by remember { mutableStateOf(LangPrefs.ui(lctx).isBlank()) }
    if (needLang) {
        LangPickerScreen { code ->
            LangPrefs.setUi(lctx, code)
            needLang = false
            lctx.findActivity()?.recreate()
        }
    } else AppBody(st)
}

@Composable
fun LangPickerScreen(onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().background(Navy).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Horus AI", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Text("Оберіть мову · Выберите язык · Choose language", color = Ink, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Ми помітили, що ви ще не обирали мову. Оберіть ту, якою вам зручніше. Мова відповідей ШІ від цього не залежить: ШІ відповідає тією мовою, якою ви пишете або говорите.", color = Ink.copy(alpha = 0.7f), fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Text("Мы заметили, что вы ещё не выбирали язык. Выберите тот, на котором вам удобнее. Язык ответов ИИ от этого не зависит: ИИ отвечает на том языке, на котором вы пишете или говорите.", color = Ink.copy(alpha = 0.7f), fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Text("We noticed you have not picked a language yet. Choose the one you prefer. The language of AI replies does not depend on it: the AI answers in the language you write or speak.", color = Ink.copy(alpha = 0.7f), fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))
        for ((code, label) in listOf("uk" to "Українська", "ru" to "Русский", "en" to "English")) {
            Button(onClick = { onPick(code) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(label) }
        }
    }
}

@Composable
fun LangRow(title: String, current: String, options: List<Pair<String, String>>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable { open = true }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, color = Gold, modifier = Modifier.weight(1f))
            Box {
                Text(options.firstOrNull { it.first == current }?.second ?: current)
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    for ((code, label) in options) {
                        DropdownMenuItem(text = { Text(label) }, onClick = { open = false; onPick(code) })
                    }
                }
            }
        }
    }
}

@Composable
fun AppBody(st: AppState) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf("chat") }
    var panel by remember { mutableStateOf(false) }
    var tutorial by remember { mutableStateOf(!st.anyActive()) }

    BackHandler(enabled = panel || screen == "settings") {
        if (panel) panel = false else screen = "chat"
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = screen == "chat",
        drawerContent = {
            ModalDrawerSheet {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge,
                    color = Gold, modifier = Modifier.padding(20.dp))
                Button(onClick = { st.newChat(); screen = "chat"; scope.launch { drawer.close() } },
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.new_chat))
                }
                Text(stringResource(R.string.recent), style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
                LazyColumn(Modifier.weight(1f)) {
                    items(st.chats.toList(), key = { it.id }) { c ->
                        NavigationDrawerItem(
                            label = { Text(if (c.title.isBlank()) stringResource(R.string.new_chat) else c.title, maxLines = 1) },
                            selected = c === st.current,
                            onClick = { st.current = c; screen = "chat"; scope.launch { drawer.close() } },
                            badge = { IconButton(onClick = { st.deleteChat(c) }) { Icon(Icons.Default.Delete, stringResource(R.string.delete_chat)) } },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }
                val vctx2 = LocalContext.current
                val vname = remember { try { vctx2.packageManager.getPackageInfo(vctx2.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NavigationDrawerItem(
                        label = { Text(stringResource(R.string.settings)) },
                        icon = { Icon(Icons.Default.Settings, null) },
                        selected = screen == "settings",
                        onClick = { screen = "settings"; scope.launch { drawer.close() } },
                        modifier = Modifier.padding(12.dp).weight(1f)
                    )
                    Text("v" + vname, fontSize = 11.sp, color = Ink.copy(alpha = 0.5f), modifier = Modifier.padding(end = 16.dp))
                }
            }
        }
    ) {
        Box(Modifier.fillMaxSize()) {
            if (screen == "settings") SettingsScreen(st, onBack = { screen = "chat" })
            else ChatScreen(st, onMenu = { scope.launch { drawer.open() } }, onPanel = { panel = true })
            if (panel) AiPanel(st, onClose = { panel = false }, onSettings = { panel = false; screen = "settings" })
            if (tutorial) TutorialDialog(onClose = { tutorial = false }, onSettings = { tutorial = false; screen = "settings" })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(st: AppState, onMenu: () -> Unit, onPanel: () -> Unit) {
    val chat = st.current
    val ctx = LocalContext.current
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    var peek by remember { mutableStateOf(false) }
    val speakingId by ttsSpeakingId
    val ttsProg by ttsProgress
    var attached by remember { mutableStateOf<Pair<String, String>?>(null) }
    var plusMenu by remember { mutableStateOf(false) }
    val soon = stringResource(R.string.soon)
    val micFail = stringResource(R.string.mic_unavailable)
    val fileFail = stringResource(R.string.file_read_fail)
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val v = runCatching {
                var name = "file"
                ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: "file"
                }
                val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                if (bytes.copyOf(minOf(bytes.size, 4000)).any { it.toInt() == 0 }) throw IllegalStateException("binary")
                name to String(bytes.copyOf(minOf(bytes.size, 200000)), Charsets.UTF_8)
            }.getOrNull()
            if (v == null) Toast.makeText(ctx, fileFail, Toast.LENGTH_SHORT).show() else attached = v
        }
    }
    var listening by remember { mutableStateOf(false) }
    var dictError by remember { mutableStateOf<String?>(null) }
    val clipM = LocalClipboardManager.current
    val copiedMsg = stringResource(R.string.err_copied)
    var dictBase by remember { mutableStateOf("") }
    val dict = remember { Dictation(ctx) }
    DisposableEffect(Unit) { onDispose { dict.stop() } }
    val beginDict: () -> Unit = {
        dictBase = input
        dict.onUpdate = { t -> input = if (dictBase.isBlank()) t else dictBase.trimEnd() + " " + t }
        dict.onEnd = { code -> listening = false; dictError = dictErrText(ctx, code, dict.debugInfo()) }
        val l = LangPrefs.voiceIn(ctx).let { if (it == "auto") "" else it }
        if (dict.micBusy()) Toast.makeText(ctx, ctx.getString(R.string.err_mic_busy_warn), Toast.LENGTH_LONG).show()
        if (dict.start(l)) { listening = true; dictError = null } else dictError = dictErrText(ctx, 103, dict.debugInfo())
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) beginDict() else Toast.makeText(ctx, micFail, Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(st.peekTick) {
        if (st.peekTick > 0) { peek = true; delay(4000); peek = false }
    }
    LaunchedEffect(chat.id, chat.msgs.size, st.busy) {
        val n = chat.msgs.size + if (st.busy) 1 else 0
        if (n > 0) list.animateScrollToItem(n - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (chat.title.isBlank()) stringResource(R.string.new_chat) else chat.title, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, null) } },
                actions = {
                    AnimatedVisibility(visible = peek, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut()) {
                        Text("⚠", color = Red, fontSize = 20.sp)
                    }
                    IconButton(onClick = onPanel) { Icon(Icons.Default.Face, stringResource(R.string.ai_panel_title)) }
                }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!st.anyActive()) {
                Text(stringResource(R.string.banner_nokeys), color = MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = 12.sp, modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(8.dp))
            }
            // TTS player bar
            if (speakingId != null) {
                Row(Modifier.fillMaxWidth().background(Panel2).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { ttsEngine?.stop(); ttsSpeakingId.value = null }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, "Stop", tint = Gold, modifier = Modifier.size(18.dp))
                    }
                    var drag by remember { mutableStateOf<Float?>(null) }
                    Slider(value = drag ?: ttsProg, onValueChange = { drag = it },
                        onValueChangeFinished = {
                            val v = drag ?: 0f
                            drag = null
                            speakingId?.let { sm -> startTts(ctx, sm, (v * ttsChunkCount).toInt()) }
                        }, modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold))
                    IconButton(onClick = { ttsEngine?.stop(); ttsSpeakingId.value = null }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.PlayArrow, "Playing", tint = Gold, modifier = Modifier.size(18.dp))
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
                contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chat.msgs.toList()) { m ->
                    Bubble(m, st, chat, speakingId,
                        onRegenerate = { msgToRegen ->
                            val idx = chat.msgs.indexOf(msgToRegen)
                            if (idx > 0) {
                                // Find the user message before this AI message
                                val userMsg = (idx - 1 downTo 0).map { chat.msgs[it] }.firstOrNull { it.role == "user" }
                                if (userMsg != null) {
                                    // Remove the user message and everything after it; handle() re-adds the user message
                                    val uIdx = chat.msgs.indexOf(userMsg)
                                    while (chat.msgs.size > uIdx) chat.msgs.removeAt(uIdx)
                                    st.scope.launch { Core.handle(ctx, st, chat, userMsg.text, userMsg.shown) }
                                }
                            }
                        }
                    )
                }
                if (st.busy) { item { Text(stringResource(R.string.thinking), color = Gold, fontSize = 13.sp) } }
            }
            dictError?.let { e ->
                Card(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).pointerInput(e) {
                            detectTapGestures(onDoubleTap = {
                                clipM.setText(AnnotatedString(e))
                                Toast.makeText(ctx, copiedMsg, Toast.LENGTH_SHORT).show()
                            })
                        }) {
                            Text(e, fontSize = 13.sp)
                            Text(stringResource(R.string.err_copy_hint), fontSize = 11.sp, color = Ink.copy(alpha = 0.5f))
                        }
                        IconButton(onClick = { dictError = null }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp)) }
                    }
                }
            }
            attached?.let { a ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📎 " + a.first, color = Gold, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                    IconButton(onClick = { attached = null }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.Bottom) {
                if (listening) {
                    IconButton(onClick = { dict.stop(); input = dictBase; listening = false }) { Icon(Icons.Default.Close, null, tint = Gold) }
                } else {
                Box {
                    IconButton(onClick = { plusMenu = true }) { Icon(Icons.Default.Add, stringResource(R.string.attach_btn), tint = Gold) }
                    DropdownMenu(expanded = plusMenu, onDismissRequest = { plusMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.attach_file)) },
                            onClick = { plusMenu = false; filePicker.launch("*/*") })
                        DropdownMenuItem(text = { Text(stringResource(R.string.attach_photo) + " · " + soon) },
                            onClick = { plusMenu = false; Toast.makeText(ctx, soon, Toast.LENGTH_SHORT).show() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.attach_video) + " · " + soon) },
                            onClick = { plusMenu = false; Toast.makeText(ctx, soon, Toast.LENGTH_SHORT).show() })
                    }
                }
                }
                BasicTextField(value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    textStyle = TextStyle(color = Ink, fontSize = 15.sp),
                    cursorBrush = SolidColor(Gold), maxLines = 5,
                    decorationBox = { inner ->
                        Box(Modifier.border(1.dp, Gold, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) Text(stringResource(R.string.type_message), color = Ink.copy(alpha = 0.5f), fontSize = 15.sp)
                            inner()
                        }
                    })
                if (listening) {
                    IconButton(onClick = { dict.stop(); listening = false }) { Icon(StopIcon, null, tint = Gold) }
                } else {
                    IconButton(onClick = {
                        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginDict()
                        else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) { Icon(MicIcon, stringResource(R.string.mic_btn), tint = Gold) }
                    IconButton(onClick = { Toast.makeText(ctx, soon, Toast.LENGTH_SHORT).show() }) {
                        Icon(WaveIcon, stringResource(R.string.voice_chat_btn), tint = Ink.copy(alpha = 0.5f))
                    }
                }
                IconButton(enabled = !st.busy && (input.isNotBlank() || attached != null), onClick = {
                    if (listening) { dict.stop(); listening = false }
                    val a = attached
                    val typed = input.trim()
                    val t = typed + if (a != null) "\n\n[" + a.first + "]\n" + a.second else ""
                    val sh = if (a != null) (typed + "\n📎 " + a.first).trim() else ""
                    input = ""; attached = null
                    st.scope.launch { Core.handle(ctx, st, chat, t.trim(), sh) }
                }) {
                    Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.send), tint = Gold)
                }
            }
        }
    }
}

@Composable
fun Bubble(
    m: Msg,
    st: AppState,
    chat: Chat,
    speakingId: Msg?,
    onRegenerate: (Msg) -> Unit
) {
    val me = m.role == "user"
    val sys = m.role == "sys"
    val clip = LocalClipboardManager.current
    val bg = when { me -> Gold.copy(alpha = 0.18f); sys -> MaterialTheme.colorScheme.errorContainer; else -> Panel2 }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (me) Alignment.End else Alignment.Start) {
        if (m.role == "ai" && m.from.isNotBlank())
            Text(m.from, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)

        Box(Modifier.widthIn(max = 320.dp).background(bg, RoundedCornerShape(14.dp)).padding(10.dp)) {
            SelectionContainer { Text(if (m.shown.isNotBlank()) m.shown else m.text, color = if (sys) MaterialTheme.colorScheme.onErrorContainer else Ink) }
        }

        // Action buttons row
        if (!sys) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                // Copy button (both user and AI)
                IconButton(onClick = { clip.setText(AnnotatedString(if (m.shown.isNotBlank()) m.shown else m.text)) }, modifier = Modifier.size(32.dp)) {
                    Icon(CopyIcon, stringResource(R.string.copy), tint = Ink.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                }
                // Share stub (paper plane) - both user and AI
                IconButton(onClick = { /* TODO: share */ }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.share_stub), tint = Ink.copy(alpha = 0.5f), modifier = Modifier.size(16.dp).rotate(-25f))
                }
                if (m.role == "ai") {
                    // TTS play/pause
                    val isSpeaking = speakingId === m
                    val bctx = LocalContext.current
                    IconButton(onClick = {
                        if (isSpeaking) {
                            ttsEngine?.stop(); ttsSpeakingId.value = null
                        } else {
                            if (ttsReady) startTts(bctx, m, 0)
                        }
                    }, modifier = Modifier.size(32.dp)) {
                        Icon(if (isSpeaking) PauseIcon else Icons.Default.PlayArrow,
                            if (isSpeaking) stringResource(R.string.tts_pause) else stringResource(R.string.tts_play),
                            tint = if (isSpeaking) Gold else Ink.copy(alpha = 0.5f),
                            modifier = Modifier.size(16.dp))
                    }
                    // Regenerate
                    IconButton(onClick = { onRegenerate(m) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.regenerate), tint = Ink.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Meta: answered by · time · think
        val parts = buildList {
            if (m.note.isNotBlank()) add(stringResource(R.string.answered_by, m.note))
            val t = fmtTime(m.sentAt); if (t.isNotBlank()) add(t)
            val th = fmtThink(m.thinkMs); if (th.isNotBlank()) add("⏱ $th")
        }
        if (parts.isNotEmpty())
            Text(parts.joinToString(" · "), fontSize = 11.sp, color = Ink.copy(alpha = 0.4f))
    }
}

private fun tutRes(p: Prov): Int = when (p) {
    Prov.GEMINI -> R.string.tut_gemini
    Prov.GROQ -> R.string.tut_groq
    Prov.OPENAI -> R.string.tut_openai
    Prov.CLAUDE -> R.string.tut_claude
    Prov.DEEPSEEK -> R.string.tut_deepseek
    Prov.CEREBRAS -> R.string.tut_cerebras
    Prov.OPENROUTER -> R.string.tut_openrouter
    Prov.MISTRAL -> R.string.tut_mistral
}

private fun tierRes(t: Int): Int = when (t) {
    0 -> R.string.tier_fast; 1 -> R.string.tier_mid; else -> R.string.tier_strong
}

@Composable
fun AiPanel(st: AppState, onClose: () -> Unit, onSettings: () -> Unit) {
    var menuFor by remember { mutableStateOf<Prov?>(null) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() }) {
        Surface(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(310.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.ai_panel_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.tap_model), fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.cat_local), color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Horus AI", fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.local_soon), fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
                    }
                    Switch(checked = false, enabled = false, onCheckedChange = {})
                }
                HorizontalDivider()
                for (p in Prov.values()) {
                    if (p == Prov.values().first { it.free == p.free }) {
                        Text(stringResource(if (p.free) R.string.cat_free else R.string.cat_paid),
                            color = Gold, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    }
                    val hasKey = st.key(p).isNotBlank()
                    val locked = st.locked[p.id] == true
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.title, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (p.free) R.string.free else R.string.paid),
                                    fontSize = 11.sp, color = if (p.free) Green else Gold)
                            }
                            if (!hasKey) {
                                Text(stringResource(R.string.no_key), fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
                            } else {
                                Box {
                                    Text(st.model(p) + "  ›", fontSize = 13.sp, color = Gold,
                                        modifier = Modifier.clickable { menuFor = p }.padding(vertical = 2.dp))
                                    DropdownMenu(expanded = menuFor == p, onDismissRequest = { menuFor = null }) {
                                        p.models.forEachIndexed { i, m ->
                                            DropdownMenuItem(text = {
                                                Column {
                                                    Text(m, fontWeight = if (m == st.model(p)) FontWeight.Bold else FontWeight.Normal)
                                                    Text(stringResource(tierRes(p.tiers[i])), fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
                                                }
                                            }, onClick = { st.pickModel(p, m); menuFor = null })
                                        }
                                    }
                                }
                                val usedT = st.used[p.id] ?: 0
                                val lim = st.effectiveLimit(p)
                                Text(fmtTokens(usedT, lim), fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
                                if (locked) Text("⚠ " + stringResource(R.string.locked), fontSize = 12.sp, color = Red)
                                else if (st.blocked[p.id] == true) Text("⚠ " + stringResource(R.string.blocked), fontSize = 12.sp, color = Red)
                            }
                        }
                        Switch(checked = st.active(p), enabled = hasKey && !locked, onCheckedChange = { st.setEnabled(p, it) })
                    }
                    HorizontalDivider()
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.discuss_mode), fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.discuss_hint), fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
                    }
                    Switch(checked = st.discuss, onCheckedChange = { st.updateDiscuss(it) })
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onSettings) { Text(stringResource(R.string.settings)) }
            }
        }
    }
}

@Composable
fun SetRow(title: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable { onClick() }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, color = Gold, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(st: AppState, onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    val clip = LocalClipboardManager.current
    var tut by remember { mutableStateOf<Prov?>(null) }
    var picker by remember { mutableStateOf<Pair<Prov, List<String>>?>(null) }
    var loadingP by remember { mutableStateOf<Prov?>(null) }
    var errMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val needKey = stringResource(R.string.need_key_first)
    val noModels = stringResource(R.string.no_models)
    var sect by remember { mutableStateOf("menu") }
    BackHandler(enabled = sect != "menu") {
        sect = if (sect == "free" || sect == "paid" || sect == "local") "ai" else "menu"
    }
    val sectTitle = when (sect) {
        "ai" -> stringResource(R.string.set_ai)
        "free" -> stringResource(R.string.cat_free)
        "paid" -> stringResource(R.string.cat_paid)
        "local" -> stringResource(R.string.cat_local)
        "lang" -> stringResource(R.string.set_lang)
        "voice" -> stringResource(R.string.set_voice)
        else -> stringResource(R.string.settings)
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text(sectTitle) },
            navigationIcon = { IconButton(onClick = {
                if (sect == "menu") onBack() else sect = if (sect == "free" || sect == "paid" || sect == "local") "ai" else "menu"
            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (sect == "menu") {
                SetRow(stringResource(R.string.set_ai)) { sect = "ai" }
                SetRow(stringResource(R.string.set_lang)) { sect = "lang" }
                SetRow(stringResource(R.string.set_voice)) { sect = "voice" }
            }
            if (sect == "voice") {
                val vctx = LocalContext.current
                var chosen by remember { mutableStateOf(LangPrefs.voice(vctx)) }
                val soonV = stringResource(R.string.soon)
                val eng = ttsEngine
                var showAll by remember { mutableStateOf(false) }
                val vAll = remember(ttsReady) {
                    runCatching { eng?.voices?.filter { it.locale.language in setOf("ru", "uk", "en") }?.sortedWith(compareBy<android.speech.tts.Voice>({ it.locale.language }, { it.name })) }.getOrNull() ?: emptyList()
                }
                val vlist = if (showAll) vAll else vAll.filter { !it.isNetworkConnectionRequired }.groupBy { it.locale.language }.flatMap { it.value.take(2) }
                Card(Modifier.fillMaxWidth().clickable { chosen = ""; LangPrefs.setVoice(vctx, "") }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.voice_default), modifier = Modifier.weight(1f), color = if (chosen.isBlank()) Gold else Ink, fontWeight = FontWeight.Bold)
                    }
                }
                for (v in vlist) {
                    Card(Modifier.fillMaxWidth().clickable { chosen = v.name; LangPrefs.setVoice(vctx, v.name) }) {
                        Row(Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(v.name + " · " + v.locale.language, modifier = Modifier.weight(1f), fontSize = 13.sp, color = if (chosen == v.name) Gold else Ink)
                            TextButton(onClick = {
                                val e = ttsEngine
                                if (e != null) {
                                    e.stop()
                                    e.voice = v
                                    val sample = when (v.locale.language) {
                                        "ru" -> "Привет! Так звучит этот голос."
                                        "uk" -> "Привіт! Так звучить цей голос."
                                        else -> "Hello! This is how this voice sounds."
                                    }
                                    e.speak(sample, TextToSpeech.QUEUE_FLUSH, null, "demo")
                                }
                            }) { Text(stringResource(R.string.voice_listen)) }
                        }
                    }
                }
                TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (showAll) R.string.voice_show_less else R.string.voice_show_all))
                }
                OutlinedButton(onClick = {
                    runCatching { vctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { Toast.makeText(vctx, vctx.getString(R.string.tts_install_fail), Toast.LENGTH_LONG).show() }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.voice_install)) }
                OutlinedButton(onClick = { Toast.makeText(vctx, soonV, Toast.LENGTH_SHORT).show() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.voice_import) + " · " + soonV)
                }
                OutlinedButton(onClick = { Toast.makeText(vctx, soonV, Toast.LENGTH_SHORT).show() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.voice_downloaded) + " · " + soonV)
                }
            }
            if (sect == "lang") {
                val sctx = LocalContext.current
                val auto = stringResource(R.string.lang_auto)
                val named = listOf("ru" to "Русский", "uk" to "Українська", "en" to "English")
                var ttsL by remember { mutableStateOf(LangPrefs.tts(sctx)) }
                var repL by remember { mutableStateOf(LangPrefs.reply(sctx)) }
                var vinL by remember { mutableStateOf(LangPrefs.voiceIn(sctx)) }
                LangRow(stringResource(R.string.lang_ui), LangPrefs.ui(sctx).ifBlank { "en" }, named) { c ->
                    LangPrefs.setUi(sctx, c); sctx.findActivity()?.recreate()
                }
                LangRow(stringResource(R.string.lang_tts), ttsL, listOf("auto" to auto) + named) { c -> ttsL = c; LangPrefs.setTts(sctx, c) }
                LangRow(stringResource(R.string.lang_reply), repL, listOf("auto" to auto) + named) { c -> repL = c; LangPrefs.setReply(sctx, c) }
                LangRow(stringResource(R.string.lang_voicein), vinL, listOf("auto" to auto) + named) { c -> vinL = c; LangPrefs.setVoiceIn(sctx, c) }
            }
            if (sect == "ai") {
                SetRow(stringResource(R.string.cat_free)) { sect = "free" }
                SetRow(stringResource(R.string.cat_paid)) { sect = "paid" }
                SetRow(stringResource(R.string.cat_local)) { sect = "local" }
            }
            if (sect == "local") {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Horus AI", fontWeight = FontWeight.Bold, color = Gold)
                        Text(stringResource(R.string.local_info), fontSize = 13.sp)
                    }
                }
            }
            if (sect == "paid") Text(stringResource(R.string.paid_note), fontSize = 13.sp)

            // TTS toggle
            if (sect == "voice") Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.tts_setting), fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.tts_hint), fontSize = 12.sp, color = Ink.copy(alpha = 0.6f))
                }
                Switch(checked = st.ttsEnabled, onCheckedChange = { st.setTts(it) })
            }
            if (sect == "voice" || sect == "menu") HorizontalDivider()

            for (p in Prov.values().filter { (sect == "free" && it.free) || (sect == "paid" && !it.free) }) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.title, fontWeight = FontWeight.Bold, color = Gold)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (p.free) R.string.free else R.string.paid),
                                fontSize = 12.sp, color = if (p.free) Green else Gold)
                        }
                        if (st.locked[p.id] == true) {
                            Text("⚠ " + stringResource(R.string.locked), color = Red, fontSize = 13.sp)
                            TextButton(onClick = { st.setLocked(p, false) }) { Text(stringResource(R.string.unlock_btn)) }
                        }
                        OutlinedTextField(value = st.key(p), onValueChange = { st.setKey(p, it.trim()) },
                            label = { Text(stringResource(R.string.key_label)) },
                            visualTransformation = PasswordVisualTransformation(), singleLine = true,
                            modifier = Modifier.fillMaxWidth())
                        Row {
                            TextButton(onClick = { clip.getText()?.text?.takeIf { it.isNotBlank() }?.let { st.setKey(p, it.trim()) } }) { Text(stringResource(R.string.paste)) }
                            TextButton(onClick = { uri.openUri(p.keyUrl) }) { Text(stringResource(R.string.get_key)) }
                            TextButton(onClick = { tut = p }) { Text(stringResource(R.string.tutorial_btn)) }
                        }
                        OutlinedTextField(value = st.models[p.id] ?: p.defaultModel,
                            onValueChange = { st.setModel(p, it.trim()) },
                            label = { Text(stringResource(R.string.model_label)) }, singleLine = true,
                            modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = {
                            if (st.key(p).isBlank()) errMsg = needKey
                            else {
                                loadingP = p
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { runCatching { Api.models(p, st.key(p)) } }
                                    loadingP = null
                                    val l = r.getOrNull()
                                    if (l == null) errMsg = r.exceptionOrNull()?.message ?: "error"
                                    else if (l.isEmpty()) errMsg = noModels
                                    else picker = p to l
                                }
                            }
                        }) { Text(stringResource(if (loadingP == p) R.string.loading_models else R.string.refresh_models)) }
                        OutlinedTextField(
                            value = (st.limits[p.id] ?: 0).let { if (it == 0) "" else it.toString() },
                            onValueChange = { v -> st.setLimit(p, v.filter { c -> c.isDigit() }.take(9).toIntOrNull() ?: 0) },
                            label = { Text(stringResource(R.string.limit_label)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true,
                            modifier = Modifier.fillMaxWidth())
                        TextButton(onClick = { st.resetUsed(p) }) { Text(stringResource(R.string.reset_counter)) }
                    }
                }
            }
            if (sect == "menu") {
                Text(stringResource(R.string.about_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.about_text), fontSize = 13.sp)
            }
        }
    }
    picker?.let { pk ->
        AlertDialog(onDismissRequest = { picker = null }, title = { Text(stringResource(R.string.pick_model)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                pk.second.forEach { m -> Text(m, modifier = Modifier.fillMaxWidth().clickable { st.pickModel(pk.first, m); picker = null }.padding(vertical = 10.dp)) }
            } }, confirmButton = {}, dismissButton = { TextButton(onClick = { picker = null }) { Text(stringResource(R.string.close)) } })
    }
    errMsg?.let { em ->
        AlertDialog(onDismissRequest = { errMsg = null }, text = { Text(em) },
            confirmButton = { TextButton(onClick = { errMsg = null }) { Text(stringResource(R.string.close)) } })
    }
    tut?.let { t ->
        AlertDialog(onDismissRequest = { tut = null }, title = { Text(t.title) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(stringResource(tutRes(t))) } },
            confirmButton = { TextButton(onClick = { uri.openUri(t.keyUrl) }) { Text(stringResource(R.string.get_key)) } },
            dismissButton = { TextButton(onClick = { tut = null }) { Text(stringResource(R.string.close)) } })
    }
}

@Composable
fun TutorialDialog(onClose: () -> Unit, onSettings: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text(stringResource(R.string.no_keys_title)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.no_keys_text)); Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.tutorial_text), fontSize = 13.sp)
        } },
        confirmButton = { TextButton(onClick = onSettings) { Text(stringResource(R.string.how_to_get)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.close)) } })
}
