package app.cellarion.scan

import android.content.Context
import app.cellarion.scan.camera.PhoneCameraPicture
import app.cellarion.scan.phone.PhoneParts

/**
 * The parts of the debug build. It starts with a made-up Cellarion and a drawn label, so everything can be tried
 * without an account. "Use your own server" connects it to a real one, and turns on the real camera. "Try out" changes
 * the camera by hand.
 */
fun makeParts(context: Context): AppParts {
    val phone = PhoneParts(context)
    val servers = Servers(PretendWorld.cellarion.toCellarion(), phone.ownServer, phone::check, phone::cellarionAt)
    val camera = TryOutCamera(PretendWorld.camera, phone.camera, isServerReal = { servers.isOwn }) { modifier ->
        PhoneCameraPicture(phone.camera, modifier)
    }
    return AppParts(
        servers,
        camera,
        // The real one: a key of one's own can be tried without an account.
        phone.ai,
        openPage = { tab, page ->
            if (servers.isOwn) tab.open(page) else PretendBrowserActivity.open(tab.context, page.page)
        },
        cameraPicture = { modifier ->
            TryOutPicture(camera, PretendWorld.cellarion.takeUnless { servers.isOwn }, modifier)
        },
    )
}

/** One for the app: the pretend browser and the menu have to reach what the app runs on. */
object PretendWorld {
    val cellarion = PretendCellarion()
    val camera = PretendCamera()
}
