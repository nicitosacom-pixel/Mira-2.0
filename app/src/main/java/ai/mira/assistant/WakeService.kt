package ai.mira.assistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
        private const val MODEL_DIR = "vosk-model-small-ru-0.22"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var audio: AudioRecord? = null
    private var model: Model? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL,
                "Mira — голосовое ожидание",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        startForeground(
            20,
            NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Mira активна")
                .setContentText("Ожидание слова «Мира»")
                .setOngoing(true)
                .build()
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (job?.isActive != true) {
            job = scope.launch { listen() }
        }
        return START_STICKY
    }

    private fun loadModel(): Model {
        val destination = File(filesDir, MODEL_DIR)
        val requiredModelFile = File(destination, "am/final.mdl")
        if (!requiredModelFile.isFile) {
            val extractionRoot = File(filesDir, "vosk-extract")
            extractionRoot.deleteRecursively()
            check(extractionRoot.mkdirs()) { "Не удалось создать каталог модели" }
            assets.open("vosk-model.zip").use { asset ->
                ZipInputStream(asset).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val target = File(extractionRoot, entry.name).canonicalFile
                        val rootPath = extractionRoot.canonicalPath + File.separator
                        check(target.path.startsWith(rootPath)) { "Недопустимый путь в архиве модели" }
                        if (entry.isDirectory) {
                            check(target.mkdirs() || target.isDirectory) { "Не удалось создать каталог модели" }
                        } else {
                            target.parentFile?.let { parent ->
                                check(parent.mkdirs() || parent.isDirectory) { "Не удалось создать каталог модели" }
                            }
                            target.outputStream().use { output -> zip.copyTo(output) }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
            val extractedModel = File(extractionRoot, MODEL_DIR)
            check(File(extractedModel, "am/final.mdl").isFile) {
                "Архив Vosk распакован не полностью или имеет неверную структуру"
            }
            destination.deleteRecursively()
            check(extractedModel.renameTo(destination)) { "Не удалось установить модель Vosk" }
            extractionRoot.deleteRecursively()
        }
        check(File(destination, "am/final.mdl").isFile) { "Файл модели Vosk не найден" }
        return Model(destination.absolutePath)
    }

    private suspend fun listen() {
        var recognizer: Recognizer? = null
        var loadedModel: Model? = null
        var recorder: AudioRecord? = null
        try {
            val activeModel = loadModel()
            loadedModel = activeModel
            model = activeModel

            val minBuffer = AudioRecord.getMinBufferSize(
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            check(minBuffer > 0) { "Устройство не поддерживает запись аудио 16 кГц" }
            val bufferSize = maxOf(minBuffer, 8192)
            val activeRecorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                16000,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            recorder = activeRecorder
            audio = activeRecorder
            check(activeRecorder.state == AudioRecord.STATE_INITIALIZED) { "Не удалось открыть микрофон" }
            activeRecorder.startRecording()

            var waitingForWakeWord = true
            val wakeGrammar = "[\\"мира\\",\\"мирочка\\",\\"миро\\",\\"[unk]\\"]"
            recognizer = Recognizer(activeModel, 16000f, wakeGrammar)
            val buffer = ByteArray(4096)

            while (currentCoroutineContext().isActive) {
                val count = activeRecorder.read(buffer, 0, buffer.size)
                if (count == AudioRecord.ERROR_DEAD_OBJECT) {
                    error("Аудиоустройство отключилось")
                }
                if (count < 0) {
                    error("Ошибка чтения микрофона: $count")
                }
                if (count == 0) continue

                val current = recognizer ?: continue
                if (current.acceptWaveForm(buffer, count)) {
                    val phrase = JSONObject(current.result)
                        .optString("text")
                        .trim()
                        .lowercase()
                    if (waitingForWakeWord &&
                        (phrase.contains("мира") || phrase.contains("мирочка"))
                    ) {
                        waitingForWakeWord = false
                        current.close()
                        recognizer = Recognizer(activeModel, 16000f)
                    } else if (!waitingForWakeWord && phrase.isNotBlank()) {
                        sendBroadcast(
                            Intent(ACTION_COMMAND)
                                .setPackage(packageName)
                                .putExtra(EXTRA_TEXT, phrase)
                        )
                        current.close()
                        recognizer = Recognizer(activeModel, 16000f, wakeGrammar)
                        waitingForWakeWord = true
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.e("MiraWake", "Voice service failed", error)
            stopSelf()
        } finally {
            try { recognizer?.close() } catch (_: Exception) { }
            try { recorder?.stop() } catch (_: Exception) { }
            recorder?.release()
            if (audio === recorder) audio = null
            try { loadedModel?.close() } catch (_: Exception) { }
            if (model === loadedModel) model = null
        }
    }

    override fun onDestroy() {
        job?.cancel()
        try { audio?.stop() } catch (_: Exception) { }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
