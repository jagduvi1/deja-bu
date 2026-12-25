package app.cellarion.scan.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Blue says yes, and is also the ground of the app's own name and of the camera's buttons. Pale is for a no. */
enum class Ground { BLUE, PALE }

/**
 * The block of colour a page can begin with, from edge to edge. It holds what matters most, large enough to be read with
 * the arm stretched out. [circle] is the size of the double circle in its corner. Null: without one.
 */
class Head(
    val ground: Ground,
    val circle: Dp? = 210.dp,
    val content: @Composable ColumnScope.() -> Unit,
)

@Composable
internal fun HeadBlock(head: Head) = OnGround(head.ground) {
    // Very large letters need all the room there is, and white on orange could not be read.
    val circle = head.circle?.takeIf { LocalDensity.current.fontScale < 1.3f }
    Surface(Modifier.fillMaxWidth(), color = groundColor(head.ground)) {
        Column(
            (if (circle == null) Modifier else Modifier.doubleCircle(head.ground, circle))
                .readableWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            content = head.content,
        )
    }
}

@Composable
internal fun groundColor(ground: Ground) = when (ground) {
    Ground.BLUE -> Blue
    Ground.PALE -> MaterialTheme.colorScheme.secondaryContainer
}

@Composable
internal fun OnGround(ground: Ground, content: @Composable () -> Unit) =
    if (ground == Ground.BLUE) OnBlue(content) else content()

/** Everything in this app has a double. For a no it is only a line: there is nothing to show. */
private fun Modifier.doubleCircle(ground: Ground, size: Dp) = drawBehind {
    val radius = size.toPx() / 2
    val back = Offset(this.size.width - radius * 0.42f, this.size.height + radius * 0.14f)
    val front = back + Offset(-46.dp.toPx(), 18.dp.toPx())
    if (ground == Ground.BLUE) {
        drawCircle(Orange, radius, back)
        drawCircle(Overprint, radius, front)
    } else {
        listOf(back, front).forEach { drawCircle(Blue, radius, it, style = Stroke(2.dp.toPx())) }
    }
}

/** One word. It is large already, so it does not grow with the member's letters. */
@Composable
fun BigWord(text: String, size: Dp, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.displayLarge
    val (letters, line) = with(LocalDensity.current) { size.toSp() to (size * 0.92f).toSp() }
    Text(text, modifier, style = style.copy(fontSize = letters, lineHeight = line))
}

/** The clock and the battery of the phone lie on the ground of the page. Black on blue is hard to read. */
@Composable
internal fun PhoneBarOn(ground: Ground?) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(window, ground) {
        val bars = WindowCompat.getInsetsController(window, view)
        val before = bars.isAppearanceLightStatusBars
        if (ground == Ground.BLUE) bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}
