package app.cellarion.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AiUseTest {
    private val none: AiUse? = null
    private val read = AiUse(2_000, dollars = 0.001, isFromPriceList = true)
    private val search = AiUse(20_000, searches = 2, dollars = 0.02, isFromPriceList = true)

    @Test
    fun `two questions about one bottle are one sum`() {
        assertEquals(AiUse(22_000, 2, 0.021, isFromPriceList = true), (read + search)?.rounded())
        assertEquals(read, read + none)
        assertEquals(read, none + read)
        assertNull(none + none)
    }

    @Test
    fun `when one of them has no price, the sum has none`() {
        assertEquals(AiUse(4_000), read + AiUse(2_000))
        assertEquals(AiUse(4_000), AiUse(2_000) + read)
    }

    @Test
    fun `every provider that can be paid knows the price of the model it recommends, or says it itself`() {
        val without = Provider.entries.filter { it.price == null }
        assertEquals(listOf(Provider.OPENROUTER, Provider.OWN), without)
    }
}
