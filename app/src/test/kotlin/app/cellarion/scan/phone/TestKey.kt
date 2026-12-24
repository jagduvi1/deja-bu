package app.cellarion.scan.phone

import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/** An ordinary key, because there is no Keystore here. */
class TestKey : StoreKey {
    private var key = newKey()

    /** Not null: how the key fails. */
    var damage: Exception? = null

    override fun get(): SecretKey = damage?.let { throw it } ?: key

    override fun replace(): SecretKey {
        damage = null
        key = newKey()
        return key
    }

    private fun newKey() = SecretKeySpec(Random.nextBytes(32), "AES")
}
