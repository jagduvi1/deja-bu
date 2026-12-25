package app.cellarion.scan

import app.cellarion.addon.Keys
import app.cellarion.addon.Right
import app.cellarion.addon.Secret
import app.cellarion.addon.fake.MemoryStore
import app.cellarion.addon.fake.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class AccountTest {
    private val keys = MemoryStore(Keys(Secret("a"), Secret("r"), expiresAt = 0, setOf(Right.WINE_MATCH)))
    private val store = MemoryStore<Remembered>()
    private val account = Account({ keys }, { store })

    @Test
    fun `what the phone knows is there without a network`() = runTest {
        store.value = Remembered("anna", "EUR")
        assertTrue(account.open())
        assertEquals(setOf(Right.WINE_MATCH), account.rights)
        assertEquals("anna", account.remembered?.username)
    }

    @Test
    fun `without keys nobody is connected, and what was left of a member goes`() = runTest {
        store.value = Remembered("anna", "EUR")
        keys.value = null
        assertFalse(account.open())
        assertNull(store.value)
    }

    @Test
    fun `news about the member keep the cellar of last time`() = runTest {
        account.update(Samples.member)
        account.rememberCellar(Samples.cellars[1].id)
        account.update(Samples.member.copy(currency = "SEK"))
        assertEquals(Remembered("anna", "SEK", Samples.cellars[1].id, Samples.member.id), store.value)
    }

    @Test
    fun `after connecting again nobody knows who it is until Cellarion says so`() = runTest {
        account.update(Samples.member)
        account.openAnew()
        assertNull(store.value?.id)
        account.update(Samples.member)
        assertEquals(Samples.member.id, store.value?.id)
    }

    @Test
    fun `forgetting leaves nothing on the phone`() = runTest {
        account.update(Samples.member)
        account.forget()
        assertNull(store.value)
        assertTrue(account.rights.isEmpty())
    }
}
