package app.cellarion.scan

import android.Manifest.permission.ACCESS_NETWORK_STATE
import android.Manifest.permission.CAMERA
import android.Manifest.permission.INTERNET
import android.app.Application
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager.GET_CONFIGURATIONS
import android.content.pm.PackageManager.GET_PERMISSIONS
import android.content.pm.PackageManager.GET_SERVICES
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith

/** The manifest as it is installed: the libraries add their own parts to it. */
@RunWith(AndroidJUnit4::class)
class ManifestTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val packages = context.packageManager

    @Test
    fun `the app asks for the camera and the network, and no library adds another permission`() {
        val asked = packages.getPackageInfo(context.packageName, GET_PERMISSIONS).requestedPermissions.orEmpty()
        // The last one only lets the app talk to itself.
        val own = "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        assertEquals(setOf(CAMERA, INTERNET, ACCESS_NETWORK_STATE, own), asked.toSet())
    }

    @Test
    fun `a phone without a camera, or with a simple one, can have the app too`() {
        val features = packages.getPackageInfo(context.packageName, GET_CONFIGURATIONS).reqFeatures.orEmpty()
        val names = features.map { it.name }
        assertTrue("android.hardware.camera" in names && "android.hardware.camera.autofocus" in names)
        assertTrue(features.none { it.flags and FeatureInfo.FLAG_REQUIRED != 0 })
    }

    @Test
    fun `the sender of technical figures that can be taken out is not there`() {
        val services = packages.getPackageInfo(context.packageName, GET_SERVICES).services.orEmpty().map { it.name }
        assertTrue(services.any { "mlkit" in it }, "the test must see something")
        assertTrue(services.none { "TransportBackendDiscovery" in it })
    }

    @Test
    fun `the two return addresses open this app, and no other address does`() {
        fun opens(address: String): String? {
            val link = Intent(Intent.ACTION_VIEW, address.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
            return packages.resolveActivity(link.setPackage(context.packageName), 0)?.activityInfo?.name
        }
        assertEquals(MainActivity::class.java.name, opens("$RETURN_ADDRESS?code=x&state=y"))
        assertEquals(MainActivity::class.java.name, opens("$RETURN_ADDRESS_OWN?code=x&state=y"))
        assertNull(opens("https://scan.cellarion.app/"))
        assertNull(opens("https://scan.cellarion.app/connected/other"))
        assertNull(opens("https://cellarion.app/connected"))
        assertNull(opens(RETURN_ADDRESS.replace("https", "http")))
    }

    @Test
    fun `nothing goes into a backup`() {
        assertEquals(0, context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }
}
