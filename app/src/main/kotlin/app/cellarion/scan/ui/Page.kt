package app.cellarion.scan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides.Companion.Bottom
import androidx.compose.foundation.layout.WindowInsetsSides.Companion.Horizontal
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cellarion.scan.R

/** Below this height a bar that stays in place would leave too little room for the rest: a phone on its side. */
private val RoomForABar = 480.dp
private val BarSpacing = Arrangement.spacedBy(12.dp)

/**
 * A screen that scrolls. [title] is what TalkBack says when the screen opens. [head] is a block of colour before the
 * content. [bottom] stays in place under the content, within reach of a thumb.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    head: Head? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val hasRoom = LocalWindowInfo.current.containerDpSize.height >= RoomForABar
    val scroll = rememberScrollState()
    PhoneBarOn(head?.ground)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (onBack != null || head != null) TopBar(head?.ground, onBack)
        },
        bottomBar = { if (bottom != null && hasRoom) BottomBar(isOverContent = scroll.canScrollForward, bottom) },
    ) { inner ->
        Column(
            Modifier.padding(inner).consumeWindowInsets(inner).fillMaxSize().verticalScroll(scroll),
        ) {
            if (head != null) HeadBlock(head)
            val top = if (onBack == null || head != null) 24.dp else 0.dp
            Column(Modifier.readableWidth().padding(start = 24.dp, end = 24.dp, top = top)) {
                content()
                Spacer(Modifier.height(24.dp))
                if (bottom != null && !hasRoom) {
                    Column(Modifier.padding(bottom = 24.dp), verticalArrangement = BarSpacing, content = bottom)
                }
            }
        }
    }
}

/** Long lines are hard to read, so on a tablet or a phone on its side the content stands in the middle. */
internal fun Modifier.readableWidth() = fillMaxWidth().wrapContentWidth().widthIn(max = 640.dp).fillMaxWidth()

/** Of the same colour as the [Head] under it, so that both are one block. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(ground: Ground?, onBack: (() -> Unit)?) {
    val bar: @Composable () -> Unit = {
        TopAppBar(
            title = {},
            navigationIcon = { if (onBack != null) BackButton(onBack) },
            colors = if (ground == null) TopAppBarDefaults.topAppBarColors()
            else TopAppBarDefaults.topAppBarColors(containerColor = groundColor(ground)),
        )
    }
    if (ground == null) bar() else OnGround(ground, bar)
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.back), contentDescription = stringResource(R.string.back))
    }
}

@Composable
private fun BottomBar(isOverContent: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Surface {
        // Shows that there is more to read behind the bar.
        if (isOverContent) HorizontalDivider()
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(Horizontal + Bottom))
                .readableWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = BarSpacing,
            content = content,
        )
    }
}
