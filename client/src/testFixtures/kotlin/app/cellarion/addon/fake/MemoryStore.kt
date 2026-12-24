package app.cellarion.addon.fake

import app.cellarion.addon.Store
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * A [Store] that forgets everything when the program ends. Like a real one it does nothing for a caller that was
 * cancelled, so a test notices when something important can be stopped halfway.
 */
class MemoryStore<T : Any>(@Volatile var value: T? = null) : Store<T> {
    override suspend fun read(): T? = value

    override suspend fun write(value: T) {
        currentCoroutineContext().ensureActive()
        this.value = value
    }

    override suspend fun clear() {
        currentCoroutineContext().ensureActive()
        value = null
    }
}
