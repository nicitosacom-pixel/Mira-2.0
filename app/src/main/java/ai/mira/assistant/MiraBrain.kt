package ai.mira.assistant
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MiraBrain(private val ctx: Context) {
    private val http = OkHttpClient.Builder().callTimeout(50, TimeUnit.SECONDS).build()
    suspend fun answer(text: String) = withContext(Dispatchers.IO) {
        val key = ctx.getSharedPreferences("mira", 0).getString("openai_key", null).orEmpty()
        if (key.isBlank()) return@withContext "Голос распознан: $text. Добавь OpenAI API-ключ в настройках для облачного интеллекта."
        val agent = AgentRouter.route(text)
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "Ты Mira, голосовой ассистент Android. Отвечай естественно и кратко по-русски. Текущий агент: $agent. Не утверждай, что выполнила действия на телефоне без инструментов."))
            .put(JSONObject().put("role", "user").put("content", text))
        val body = JSONObject().put("model", "gpt-4o-mini").put("messages", messages)
        val req = Request.Builder().url("https://api.openai.com/v1/chat/completions")
            .header("Authorization", "Bearer $key")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        try {
            http.newCall(req).execute().use { r ->
                val raw = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    "Ошибка облачного ИИ: HTTP ${r.code}. Проверь ключ и сеть."
                } else {
                    val content = JSONObject(raw)
                        .optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("message")
                        ?.optString("content")
                        ?.trim()
                    content?.takeIf { it.isNotEmpty() } ?: "Не удалось получить ответ."
                }
            }
        } catch (_: Exception) { "Нет связи с облачным интеллектом. Локальное распознавание остаётся доступным." }
    }
}
