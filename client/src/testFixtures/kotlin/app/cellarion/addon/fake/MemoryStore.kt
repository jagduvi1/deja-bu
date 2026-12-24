package app.cellarion.addon.fake

import app.cellarion.addon.Store

/** A [Store] that forgets everything when the program ends. */
class MemoryStore<T : Any>(@Volatile var value: T? = null) : Store<T> {
    override suspend fun read(): T? = value

    override suspend fun write(value: T) {
        this.value = value
    }

    override suspend fun clear() {
        value = null
    }
}
