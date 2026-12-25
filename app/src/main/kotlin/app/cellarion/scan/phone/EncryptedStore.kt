package app.cellarion.scan.phone

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import app.cellarion.addon.Store
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** What [EncryptedStore] encrypts with. */
interface StoreKey {
    /** Fails when the key is damaged. */
    fun get(): SecretKey

    /** Another key in its place. What was encrypted with the old one can never be read again. */
    fun replace(): SecretKey
}

/**
 * Keeps one thing in [file], encrypted with [key]. Only the [name] can be read there: the key stays in this phone's
 * Keystore. What cannot be opened any more counts as nothing, and the member connects again.
 */
class EncryptedStore<T : Any>(
    private val file: DataStore<Preferences>,
    private val key: StoreKey,
    name: String,
    private val type: KSerializer<T>,
) : Store<T> {
    private val entry = byteArrayPreferencesKey(name)

    override suspend fun read(): T? {
        val sealed = file.data.first()[entry] ?: return null
        return inBackground {
            val plain = twice { open(sealed) } ?: return@inBackground null
            try {
                json.decodeFromString(type, plain.decodeToString())
            } catch (_: IllegalArgumentException) {
                // Written by another version of the app.
                null
            }
        }
    }

    /**
     * With a damaged key nothing here can be read any more. So a new one takes its place, and the app goes on. Not at
     * the first trouble: everything else that was encrypted with the old key is lost with it.
     */
    override suspend fun write(value: T) {
        val plain = json.encodeToString(type, value).encodeToByteArray()
        val sealed = inBackground { twice { seal(plain, key.get()) } ?: seal(plain, key.replace()) }
        file.edit { it[entry] = sealed }
    }

    override suspend fun clear() {
        file.edit { it.remove(entry) }
    }

    /** The Keystore is another program, and can take its time. */
    private suspend fun <R> inBackground(work: suspend () -> R): R = withContext(Dispatchers.IO) { work() }

    /** Some phones say no once, for example right after they were switched on. */
    private suspend fun twice(work: () -> ByteArray): ByteArray? = orNull(work) ?: run {
        delay(PAUSE)
        orNull(work)
    }

    /** Null when the Keystore cannot do it. ProviderException is how some phones say that it is in trouble. */
    private fun orNull(work: () -> ByteArray): ByteArray? = try {
        work()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: ProviderException) {
        null
    }

    /** The number that makes each result different is made by the Keystore, and stands in front. */
    private fun seal(plain: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key) }
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun open(sealed: ByteArray): ByteArray {
        if (sealed.size < IV_BYTES) throw GeneralSecurityException("Too short")
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key.get(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    private companion object {
        const val AES_GCM = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        val PAUSE = 300.milliseconds
        val json = Json { ignoreUnknownKeys = true }
    }
}
