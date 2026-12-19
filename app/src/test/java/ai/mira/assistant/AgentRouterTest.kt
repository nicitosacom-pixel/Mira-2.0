package ai.mira.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentRouterTest {
    @Test fun routesProgrammingRequestsToDeveloper() {
        assertEquals("Разработчик", AgentRouter.route("Исправь ошибку в Android-коде"))
    }

    @Test fun routesSearchRequestsToSearch() {
        assertEquals("Поиск", AgentRouter.route("Поищи последние новости"))
    }

    @Test fun routesPlanningRequestsToPlanner() {
        assertEquals("Планировщик", AgentRouter.route("Напомни мой план на завтра"))
    }

    @Test fun routesTranslationRequestsToCommunications() {
        assertEquals("Коммуникации", AgentRouter.route("Переведи это сообщение"))
    }

    @Test fun routesAnalysisRequestsToAnalyst() {
        assertEquals("Аналитик", AgentRouter.route("Сравни эти документы"))
    }

    @Test fun usesMainAgentForUnknownOrBlankInput() {
        assertEquals("Главный агент", AgentRouter.route("Привет, Мира"))
        assertEquals("Главный агент", AgentRouter.route("   "))
    }

    @Test fun routingIgnoresCaseAndSurroundingWhitespace() {
        assertEquals("Поиск", AgentRouter.route("  НАЙДИ информацию  "))
    }
}
