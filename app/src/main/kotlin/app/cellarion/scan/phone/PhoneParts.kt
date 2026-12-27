package app.cellarion.scan.phone

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import app.cellarion.addon.Connection
import app.cellarion.addon.HttpCellarionApi
import app.cellarion.addon.HttpTokenEndpoint
import app.cellarion.addon.KeyKeeper
import app.cellarion.addon.Keys
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Server
import app.cellarion.addon.ServerCheck
import app.cellarion.addon.Store
import app.cellarion.addon.check
import app.cellarion.ai.Provider
import app.cellarion.ai.toLabelAi
import app.cellarion.scan.AppParts
import app.cellarion.scan.CELLARION_APP
import app.cellarion.scan.Cellarion
import app.cellarion.scan.R
import app.cellarion.scan.RETURN_ADDRESS
import app.cellarion.scan.RETURN_ADDRESS_OWN
import app.cellarion.scan.Servers
import app.cellarion.scan.ai.AiParts
import app.cellarion.scan.camera.MlKitText
import app.cellarion.scan.camera.PhoneCamera
import app.cellarion.scan.camera.PhoneCameraPicture
import app.cellarion.scan.connect.SignInTab
import java.io.File
import java.security.KeyStore
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.serializer
import okhttp3.OkHttpClient

/** The real parts: this phone's camera, network and Keystore, and real servers. Made once for the app. */
class PhoneParts(
    private val context: Context,
    private val key: StoreKey = KeystoreKey(),
    private val authorities: () -> KeyStore = ::authoritiesOnThisPhone,
) {
    val camera = PhoneCamera(context, MlKitText())
    private val network = PhoneNetwork(context)

    /** In a folder that is never copied to a backup or to another phone. */
    private val file = PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }) {
        File(context.noBackupFilesDir, "kept.preferences_pb")
    }

    /** A shop has a weak network, so the app is patient: an answer that is given up on is lost. */
    private val http = OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).build()

    /** The member's own server, when they have one. */
    val ownServer: Store<Server> = store("own server")

    /** An authority of the member's own counts only for an address of their own, never for a provider. */
    val ai = AiParts(
        store("own ai"),
        store("ai count"),
        open = { it.toLabelAi(if (it.provider == Provider.OWN) clientFor(it.host) else http) },
        testLabel = { LabelPhoto(context.resources.openRawResource(R.raw.test_label).use { it.readBytes() }) },
        month = { YearMonth.now().toString() },
    )

    fun toAppParts() = AppParts(
        Servers(cellarionAt(CELLARION_APP, http, RETURN_ADDRESS), ownServer, ::check, ::cellarionAt),
        camera,
        ai,
        openPage = SignInTab::open,
        cameraPicture = { modifier -> PhoneCameraPicture(camera, modifier) },
    )

    suspend fun check(server: Server): ServerCheck = server.check(clientFor(server.host))

    /** A member's own server. */
    suspend fun cellarionAt(server: Server): Cellarion = cellarionAt(server, clientFor(server.host), RETURN_ADDRESS_OWN)

    /** A phone has more than a hundred authorities, and reading them takes a moment. */
    private suspend fun clientFor(host: String) = withContext(Dispatchers.IO) { http.trustedAt(host, authorities) }

    /** The stores have the server in their names, so the keys of one can never be sent to another. */
    private fun cellarionAt(server: Server, client: OkHttpClient, returnAddress: String): Cellarion {
        val at = "at ${server.address} as ${server.clientId}"
        val keys = store<Keys>("keys $at")
        val endpoint = HttpTokenEndpoint(server, client)
        val keeper = KeyKeeper(keys, endpoint, networkWithin = network::within)
        return Cellarion(
            server,
            HttpCellarionApi(server, keeper, client),
            Connection(server, returnAddress, store("attempt $at"), endpoint, keeper),
            keys,
            remembered = store("member $at"),
            hasNetwork = network.isThere,
        )
    }

    private inline fun <reified T : Any> store(name: String): Store<T> =
        EncryptedStore(file, key, name, serializer<T>())
}
