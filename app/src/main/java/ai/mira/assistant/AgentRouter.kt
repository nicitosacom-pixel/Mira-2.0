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
            listOf("найди", "поищи", "интернет", "новости").any(normalized::contains) -> "Поиск"
            listOf("план", "напомни", "расписан").any(normalized::contains) -> "Планировщик"
            listOf("переведи", "перевод", "напиши").any(normalized::contains) -> "Коммуникации"
            listOf("анализ", "сравни", "документ").any(normalized::contains) -> "Аналитик"
            else -> "Главный агент"
        }
    }
}
