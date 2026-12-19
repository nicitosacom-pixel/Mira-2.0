package ai.mira.assistant
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private lateinit var receiver: BroadcastReceiver
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it[Manifest.permission.RECORD_AUDIO] == true) startListening()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                val phrase = i?.getStringExtra(WakeService.EXTRA_TEXT) ?: return
                MiraUi.status.value = "Обрабатываю запрос…"
                lifecycleScope.launch {
                    val answer = MiraBrain(this@MainActivity).answer(phrase)
                    MiraUi.status.value = answer
                    tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "mira")
                }
            }
        }
        ContextCompat.registerReceiver(this, receiver, IntentFilter(WakeService.ACTION_COMMAND), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent { MiraScreen({ ensurePermissions() }, { stopService(Intent(this, WakeService::class.java)); MiraUi.active.value = false }) }
    }
    private fun ensurePermissions() {
        val p = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (p.isEmpty()) startListening() else permissionLauncher.launch(p.toTypedArray())
    }
    private fun startListening() {
        ContextCompat.startForegroundService(this, Intent(this, WakeService::class.java))
        MiraUi.active.value = true
        MiraUi.status.value = "Слушаю фразу «Мира»"
    }
    override fun onInit(s: Int) { if (s == TextToSpeech.SUCCESS) tts?.language = Locale("ru", "RU") }
    override fun onDestroy() { try { unregisterReceiver(receiver) } catch (_: Exception) {}; tts?.shutdown(); super.onDestroy() }
}
object MiraUi {
    val active = mutableStateOf(false)
    val status = mutableStateOf("Запусти Миру, чтобы включить голосовое ожидание")
}
@Composable private fun MiraScreen(start: () -> Unit, stop: () -> Unit) {
    val active by MiraUi.active
    val status by MiraUi.status
    val context = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }
    var apiKey by remember { mutableStateOf(context.getSharedPreferences("mira", 0).getString("openai_key", "").orEmpty()) }
    val anim = rememberInfiniteTransition(label = "orb")
    val pulse by anim.animateFloat(.94f, 1.06f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "pulse")
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9B8CFF))) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF070918), Color(0xFF17102F), Color(0xFF050713)))).padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
                Text("M I R A", color = Color.White, fontSize = 18.sp)
                Box(Modifier.size(220.dp).scale(pulse).background(Brush.radialGradient(listOf(Color(0xFFC9BFFF), Color(0xFF7560E8), Color(0xFF203D88), Color.Transparent)), CircleShape))
                Text(if (active) "Я рядом" else "Твой голосовой помощник", color = Color.White, fontSize = 22.sp)
                Text(status, color = Color(0xFFC1BED7), fontSize = 14.sp)
                Button(onClick = { if (active) stop() else start() }, shape = RoundedCornerShape(24.dp)) { Text(if (active) "Остановить ожидание" else "Включить голосовое ожидание") }
                TextButton(onClick = { showSettings = true }) { Text("Настроить интеллект", color = Color(0xFFBEB3FF)) }
                Text("Скажи «Мира» • локальное распознавание • агенты", color = Color.Gray, fontSize = 11.sp)
            }
        }
        if (showSettings) AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Подключение ИИ") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("OpenAI API-ключ хранится локально на устройстве.")
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API key") }, singleLine = true)
            } },
            confirmButton = { TextButton(onClick = {
                context.getSharedPreferences("mira", 0).edit().putString("openai_key", apiKey.trim()).apply()
                showSettings = false
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Отмена") } }
        )
    }
}
