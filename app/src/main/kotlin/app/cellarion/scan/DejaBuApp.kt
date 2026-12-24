package app.cellarion.scan

import android.app.Application

class DejaBuApp : Application() {
    /** Made once: two key keepers would renew the same keys twice, and Cellarion would end the connection. */
    val parts: AppParts by lazy { makeParts(this) }
}
