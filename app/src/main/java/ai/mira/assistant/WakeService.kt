package ai.mira.assistant
import android.app.*
import android.content.Intent
import android.media.*
import android.os.*
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.zip.ZipInputStream

class WakeService : Service() {
    companion object {
        const val ACTION_COMMAND = "ai.mira.assistant.COMMAND"
        const val EXTRA_TEXT = "text"
        private const val CHANNEL = "mira_voice"
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var audio: AudioRecord? = null
    private var model: Model? = null
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val c = NotificationChannel(CHANNEL, "Mira — голосовое ожидание", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(c)
        }
        startForeground(20, NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Mira активна")
            .setContentText("Ожидание слова «Мира»").setOngoing(true).build())
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (job == null) job = scope.launch { listen() }
        return START_STICKY
    }
    private suspend fun listen() {
        var rec: Recognizer? = null
        try {
            val dir = File(filesDir, "vosk-model-small-ru-0.22")
            if (!dir.exists()) {
                assets.open("vosk-model.zip").use { input -> ZipInputStream(input).use { zip ->
                    var e = zip.nextEntry
                    while (e != null) {
                        val out = File(filesDir, e.name)
                        if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); out.outputStream().use { zip.copyTo(it) } }
                        zip.closeEntry()
                        e = zip.nextEntry
                    }
                } }
            }
            val loadedModel = Model(dir.absolutePath)
            model = loadedModel
            val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192))
            val a = audio!!
            check(a.state == AudioRecord.STATE_INITIALIZED) { "Не удалось открыть микрофон" }
            a.startRecording()
            var waiting = true
            rec = Recognizer(loadedModel, 16000f, "[\"мира\",\"мирочка\",\"миро\",\"[unk]\"]")
            val buf = ByteArray(4096)
            while (isActive) {
                val n = a.read(buf, 0, buf.size)
                if (n <= 0) continue
                val currentRecognizer = rec ?: continue
                if (currentRecognizer.acceptWaveForm(buf, n)) {
                    val phrase = JSONObject(currentRecognizer.result).optString("text").lowercase()
                    if (waiting && (phrase.contains("мира") || phrase.contains("мирочка"))) {
                        waiting = false
                        currentRecognizer.close()
                        rec = Recognizer(loadedModel, 16000f)
                    } else if (!waiting && phrase.isNotBlank()) {
                        sendBroadcast(Intent(ACTION_COMMAND).setPackage(packageName).putExtra(EXTRA_TEXT, phrase))
                        currentRecognizer.close()
                        rec = Recognizer(loadedModel, 16000f, "[\"мира\",\"мирочка\",\"миро\",\"[unk]\"]")
                        waiting = true
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("MiraWake", "Voice service failed", e)
        } finally {
            try { rec?.close() } catch (_: Exception) {}
            try { audio?.stop() } catch (_: Exception) {}
            audio?.release()
            audio = null
        }
    }
    override fun onDestroy() {
        job?.cancel(); scope.cancel()
        try { audio?.stop() } catch (_: Exception) {}
        audio?.release(); model?.close()
        super.onDestroy()
    }
    override fun onBind(i: Intent?): IBinder? = null
}
