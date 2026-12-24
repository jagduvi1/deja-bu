package app.cellarion.scan.phone

import java.security.KeyStore
import javax.net.ssl.SSLSocketFactory
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

/** Somebody made an authority of their own for their server at home. */
class HomeAuthority {
    private val authority = HeldCertificate.Builder().certificateAuthority(0).build()

    /** The authorities of a phone where they installed it. */
    val onThePhone: KeyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null)
        setCertificateEntry("user:home", authority.certificate)
    }

    fun certificateFor(host: String): SSLSocketFactory {
        val certificate = HeldCertificate.Builder().signedBy(authority).addSubjectAlternativeName(host).build()
        return HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory()
    }
}
