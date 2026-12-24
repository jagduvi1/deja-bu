package app.cellarion.scan.phone

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** This app's key in the Keystore of the phone, made at the first use. Nobody can read it, not even this app. */
class KeystoreKey : StoreKey {
    private var known: SecretKey? = null

    @Synchronized
    override fun get(): SecretKey = known ?: (inKeystore() ?: newKey()).also { known = it }

    @Synchronized
    override fun replace(): SecretKey = newKey().also { known = it }

    private fun inKeystore(): SecretKey? =
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(NAME, null) as? SecretKey

    /** Takes the place of the one that had the [NAME] before. */
    private fun newKey(): SecretKey {
        val description = KeyGenParameterSpec
            .Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        return generator.apply { init(description) }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val NAME = "what the app keeps"
    }
}
