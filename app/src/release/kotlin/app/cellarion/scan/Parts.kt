package app.cellarion.scan

import android.content.Context
import app.cellarion.scan.phone.PhoneParts

fun makeParts(context: Context): AppParts = PhoneParts(context).toAppParts()
