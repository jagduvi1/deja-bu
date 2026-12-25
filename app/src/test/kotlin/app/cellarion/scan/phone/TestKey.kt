package app.cellarion.scan.phone

import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

/** An ordinary key, because there is no Keystore here. */
class TestKey : StoreKey {
    private var key = newKey()

    /** Not null: how the key fails. */
    var damage: Exception? = null

    /** How often it fails, and then it is well again. */
    var failsFor = Int.MAX_VALUE
    var replaced = 0
        private set

    override fun get(): SecretKey {
        damage?.let { if (failsFor-- > 0) throw it }
        return key
    }

    override fun replace(): SecretKey {
        replaced++
        damage = null
        key = newKey()
        return key
    }

    private fun newKey() = SecretKeySpec(Random.nextBytes(32), "AES")
}
