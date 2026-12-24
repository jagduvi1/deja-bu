package app.cellarion.scan

import android.content.Context

/** The parts of the debug build. All of them are made up, and the menu in the camera picture changes what they do. */
fun makeParts(@Suppress("UNUSED_PARAMETER") context: Context): AppParts = PretendWorld.parts

/** One for the app: the pretend browser and the menu have to reach what the app runs on. */
object PretendWorld {
    val cellarion = PretendCellarion()
    val camera = PretendCamera()

    val parts = cellarion.partsWith(
        camera,
        openPage = { context, page ->
            context.startActivity(PretendBrowserActivity.intent(context, page))
            true
        },
        cameraPicture = { modifier -> PretendCameraPicture(camera, cellarion, modifier) },
    )
}
