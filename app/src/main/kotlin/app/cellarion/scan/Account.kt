package app.cellarion.scan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.CellarId
import app.cellarion.addon.Keys
import app.cellarion.addon.Member
import app.cellarion.addon.Right
import app.cellarion.addon.Store

/** Who is connected, what they allowed, and the little that this phone remembers about them. */
class Account(private val keys: Store<Keys>, private val store: Store<Remembered>) {
    var rights: Set<Right> by mutableStateOf(emptySet())
        private set
    var remembered: Remembered? by mutableStateOf(null)
        private set

    /** Reads what the phone knows, without a network. False when nobody is connected. */
    suspend fun open(): Boolean {
        rights = keys.read()?.rights ?: return false
        remembered = store.read()
        return true
    }

    suspend fun update(member: Member) {
        rights = member.rights
        remember(Remembered(member.username, member.currency, remembered?.lastCellar))
    }

    suspend fun rememberCellar(cellar: CellarId) {
        remembered?.let { remember(it.copy(lastCellar = cellar)) }
    }

    /** Cellarion says that this is not allowed: the member may have changed it there. */
    fun lost(right: Right) {
        rights = rights - right
    }

    suspend fun forget() {
        rights = emptySet()
        remembered = null
        store.clear()
    }

    private suspend fun remember(now: Remembered) {
        remembered = now
        store.write(now)
    }
}
