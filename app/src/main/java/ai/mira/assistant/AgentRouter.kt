package ai.mira.assistant

/**
 * Deterministic intent routing kept independent of Android so it can be unit-tested.
 */
internal object AgentRouter {
    fun route(text: String): String {
        val normalized = text.trim().lowercase()
        return when {
            normalized.isEmpty() -> "Главный агент"
            listOf("код", "программ", "ошибк", "android").any { keyword -> normalized.contains(keyword) } -> "Разработчик"
            listOf("найди", "поищи", "интернет", "новости").any { keyword -> normalized.contains(keyword) } -> "Поиск"
            listOf("план", "напомни", "расписан").any { keyword -> normalized.contains(keyword) } -> "Планировщик"
            listOf("переведи", "перевод", "напиши").any { keyword -> normalized.contains(keyword) } -> "Коммуникации"
            listOf("анализ", "сравни", "документ").any { keyword -> normalized.contains(keyword) } -> "Аналитик"
            else -> "Главный агент"
        }
    }
}
