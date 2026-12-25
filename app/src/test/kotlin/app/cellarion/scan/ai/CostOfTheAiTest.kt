package app.cellarion.scan.ai

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class CostOfTheAiTest {
    @Test
    fun `a sum of money is said with its first two figures, however small it is`() {
        val sums = listOf(0.00043, 0.0000312, 0.022, 0.143, 0.00999)
        assertEquals(listOf("0.043", "0.0031", "2.2", "14", "1"), sums.map { centsInWords(it, Locale.ENGLISH) })
        assertEquals("0,043", centsInWords(0.00043, Locale.GERMAN))
    }
}
