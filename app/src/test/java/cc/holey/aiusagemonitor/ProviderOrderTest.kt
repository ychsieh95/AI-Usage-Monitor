package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.model.ProviderOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderOrderTest {
    @Test fun savedOrderIgnoresUnknownNamesAndDuplicatesAndIncludesNewProviders() {
        assertEquals(
            listOf(Provider.GROK, Provider.CODEX, Provider.CLAUDE, Provider.GEMINI),
            ProviderOrder.decode("GROK,UNKNOWN,CODEX,GROK"),
        )
        assertEquals(Provider.entries.toList(), ProviderOrder.decode(null))
    }

    @Test fun movesRetainEveryProviderAndSurvivePreferenceEncoding() {
        val order = ProviderOrder.move(Provider.entries.toList(), Provider.CODEX, -1)
        assertEquals(listOf(Provider.CODEX, Provider.CLAUDE, Provider.GEMINI, Provider.GROK), order)
        assertEquals(order, ProviderOrder.decode(order.joinToString(",") { it.name }))
        assertEquals(Provider.entries.toList(), ProviderOrder.move(order, Provider.CODEX, 1))
    }

    @Test fun firstAndLastProvidersCannotMoveBeyondListBounds() {
        val order = Provider.entries.toList()
        assertEquals(order, ProviderOrder.move(order, order.first(), -1))
        assertEquals(order, ProviderOrder.move(order, order.last(), 1))
        assertEquals(Provider.entries.toSet(), ProviderOrder.move(listOf(Provider.CODEX), Provider.GROK, -1).toSet())
    }
}
