package app.cellarion.scan.phone

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.edit
import app.cellarion.addon.Store
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Keeps one thing in [file], encrypted with [key]. Only the [name] can be read there: the key stays in this phone's
 * Keystore. What cannot be opened any more counts as nothing, and the member connects again.
 */
class EncryptedStore<T : Any>(
    private val file: DataStore<Preferences>,
    private val key: () -> SecretKey,
    name: String,
    private val type: KSerializer<T>,
) : Store<T> {
    private val entry = byteArrayPreferencesKey(name)

    override suspend fun read(): T? {
        val sealed = file.data.first()[entry] ?: return null
        return inBackground {
            try {
                json.decodeFromString(type, open(sealed).decodeToString())
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: ProviderException) {
                // How the Keystore of a phone says that it is in trouble.
                null
            } catch (_: IllegalArgumentException) {
                // Written by another version of the app.
                null
            }
        }
    }

    override suspend fun write(value: T) {
        val sealed = inBackground { seal(json.encodeToString(type, value).encodeToByteArray()) }
        file.edit { it[entry] = sealed }
    }

    override suspend fun clear() {
        file.edit { it.remove(entry) }
    }

    /** The Keystore is another program, and can take its time. */
    private suspend fun <R> inBackground(work: () -> R): R = withContext(Dispatchers.IO) { work() }

    /** The number that makes each result different is made by the Keystore, and stands in front. */
    private fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun open(sealed: ByteArray): ByteArray {
        if (sealed.size < IV_BYTES) throw GeneralSecurityException("Too short")
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    private companion object {
        const val AES_GCM = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** This app's key in the Keystore of the phone, made at the first use. Nobody can read it, not even this app. */
fun keyInKeystore(): SecretKey {
    val keystore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    (keystore.getKey(KEY_NAME, null) as? SecretKey)?.let { return it }

    val description = KeyGenParameterSpec
        .Builder(KEY_NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(description) }.generateKey()
}

private const val KEYSTORE = "AndroidKeyStore"
private const val KEY_NAME = "what the app keeps"
