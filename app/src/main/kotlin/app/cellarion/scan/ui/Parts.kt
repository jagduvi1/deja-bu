package app.cellarion.scan.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

// The few pieces that more than one screen is made of.

@Composable
fun Title(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
}

/** The one thing to do on a screen. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick,
        modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = colors.tertiary, contentColor = colors.onTertiary),
    ) { ButtonText(text) }
}

@Composable
fun SecondButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick,
        modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.38f)),
    ) { ButtonText(text) }
}

@Composable
private fun ButtonText(text: String) = Text(text, textAlign = TextAlign.Center)

private val LinkPadding = 12.dp

/** A quiet button. Its words begin where the text above begins, unless something stands before it in the same line. */
@Composable
fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isEnabled: Boolean = true,
    isAfterText: Boolean = false,
    @DrawableRes icon: Int? = null,
) {
    val start = if (isAfterText) 0.dp else -LinkPadding
    TextButton(
        onClick,
        modifier.offset(x = start).heightIn(min = 48.dp),
        isEnabled,
        contentPadding = PaddingValues(horizontal = LinkPadding),
    ) {
        Text(text, textDecoration = TextDecoration.Underline)
        if (icon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp))
        }
    }
}

/** A text that can change while the member looks at the screen. TalkBack reads it out when it does. */
@Composable
fun News(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
) {
    Text(text, modifier.semantics { liveRegion = LiveRegionMode.Polite }, color, style = style)
}

@Composable
fun Working(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(24.dp), color = LocalContentColor.current, strokeWidth = 3.dp)
        Spacer(Modifier.width(16.dp))
        News(text)
    }
}

/** The black line between two facts. */
@Composable
fun Rule(modifier: Modifier = Modifier) = HorizontalDivider(modifier, 2.dp, MaterialTheme.colorScheme.onSurface)

/**
 * "Your taste ... Close": what it is about, and at the other end what there is to say. TalkBack reads it as one.
 * [note] stands under what it is about, and [share] is how much of the line the two get.
 */
@Composable
fun Fact(
    about: String,
    words: List<String>,
    modifier: Modifier = Modifier,
    isBold: Boolean = false,
    note: String? = null,
    share: Float = 0.4f,
) {
    Column(modifier) {
        Rule()
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp).semantics(mergeDescendants = true) {}) {
            Column(Modifier.weight(share).padding(end = 12.dp)) {
                Text(
                    about,
                    fontWeight = if (isBold) FontWeight.Bold else null,
                    style = MaterialTheme.typography.bodyLarge,
                )
                if (note != null) SmallText(note)
            }
            Column(Modifier.weight(1 - share), horizontalAlignment = Alignment.End) {
                words.forEach {
                    Text(
                        it,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

@Composable
fun SmallText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}
