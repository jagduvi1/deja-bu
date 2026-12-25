package app.cellarion.scan.phone

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cellarion.addon.Keys
import app.cellarion.addon.Right
import app.cellarion.addon.Secret
import app.cellarion.addon.Server
import java.io.File
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import org.junit.Rule
import org.junit.rules.TemporaryFolder

/** The Keystore of a phone is not here, so the key is an ordinary one. Everything else is what the app runs on. */
class EncryptedStoreTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val path by lazy { File(folder.root, "kept.preferences_pb") }
    private val keys = Keys(Secret("the access key"), Secret("the refresh key"), 1_000, Right.entries.toSet())

    private fun TestScope.file() = PreferenceDataStoreFactory.create(scope = backgroundScope) { path }

    @Test
    fun `what is written can be read, and nobody can read it in the file`() = runTest {
        val key = TestKey()
        val store = EncryptedStore(file(), key, "keys", serializer<Keys>())
        assertNull(store.read())
        store.write(keys)
        assertEquals(keys, store.read())

        val onDisk = path.readBytes().decodeToString()
        for (secret in listOf("the access key", "the refresh key", "wine_match", "WINE_MATCH")) {
            assertFalse(secret in onDisk)
        }
        store.clear()
        assertNull(store.read())
    }

    @Test
    fun `the same thing never looks the same twice`() = runTest {
        val key = TestKey()
        val store = EncryptedStore(file(), key, "keys", serializer<Keys>())
        val seen = List(3) {
            store.write(keys)
            path.readBytes().toList()
        }
        assertEquals(3, seen.toSet().size)
    }

    @Test
    fun `without its key, or as something else, it counts as nothing`() = runTest {
        val file = file()
        val key = TestKey()
        EncryptedStore(file, key, "keys", serializer<Keys>()).write(keys)

        val otherKey = TestKey()
        assertNull(EncryptedStore(file, otherKey, "keys", serializer<Keys>()).read())
        assertNull(EncryptedStore(file, key, "keys", serializer<Server>()).read())
        assertNull(EncryptedStore(file, key, "other", serializer<Keys>()).read())
    }

    /** A new key would make everything else in the file worthless. */
    @Test
    fun `a Keystore that says no once is asked again, and the key stays`() = runTest {
        val key = TestKey()
        val store = EncryptedStore(file(), key, "keys", serializer<Keys>())
        store.write(keys)
        for (use in listOf<suspend () -> Unit>({ assertEquals(keys, store.read()) }, { store.write(keys) })) {
            key.damage = ProviderException()
            key.failsFor = 1
            use()
        }
        assertEquals(0, key.replaced)
        assertEquals(keys, store.read())
    }

    /** Else every press of Connect would close the app. */
    @Test
    fun `a damaged key is replaced as soon as something new is stored`() = runTest {
        val file = file()
        for (damage in listOf(UnrecoverableKeyException(), ProviderException())) {
            val key = TestKey()
            val store = EncryptedStore(file, key, "keys $damage", serializer<Keys>())
            store.write(keys)
            key.damage = damage
            assertNull(store.read())
            store.write(keys)
            assertEquals(keys, store.read())
        }
    }
}
