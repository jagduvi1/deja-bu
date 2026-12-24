package app.cellarion.scan

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.cellarion.addon.Right
import app.cellarion.scan.ui.DejaBuTheme
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.SecondButton
import app.cellarion.scan.ui.Title

/**
 * Stands in for Cellarion's page in the browser. It goes back to the app the way a browser does: with an address. The
 * phone's Back button is a member who closes the page.
 */
class PretendBrowserActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val page = checkNotNull(intent.getStringExtra(PAGE))
        setContent {
            DejaBuTheme {
                AllowPage(
                    onAllow = { rights -> goBackWith(PretendWorld.cellarion.allow(page, rights)) },
                    onCancel = { goBackWith(PretendWorld.cellarion.cancel(page)) },
                )
            }
        }
    }

    private fun goBackWith(address: String) {
        startActivity(
            Intent(Intent.ACTION_VIEW, address.toUri(), this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    companion object {
        private const val PAGE = "page"

        fun open(context: Context, page: String): Boolean {
            context.startActivity(Intent(context, PretendBrowserActivity::class.java).putExtra(PAGE, page))
            return true
        }
    }
}

@Composable
private fun AllowPage(onAllow: (Set<Right>) -> Unit, onCancel: () -> Unit) {
    var rights by remember { mutableStateOf(Right.entries.toSet()) }
    val title = stringResource(R.string.debug_page_title)
    Page(
        title,
        bottom = {
            MainButton(stringResource(R.string.debug_page_allow), { onAllow(rights) })
            SecondButton(stringResource(R.string.debug_page_cancel), onCancel)
        },
    ) {
        Title(title)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.debug_page_what))
        Spacer(Modifier.height(16.dp))
        listOf(
            Right.WINE_MATCH to R.string.debug_page_ask,
            Right.WISHLIST_ADD to R.string.debug_page_wish,
            Right.BOTTLES_ADD to R.string.debug_page_bottle,
            Right.WINE_TELL to R.string.debug_page_tell,
        ).forEach { (right, text) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(right in rights, role = Role.Checkbox) { isOn ->
                        rights = if (isOn) rights + right else rights - right
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(right in rights, onCheckedChange = null, Modifier.padding(end = 12.dp))
                Text(stringResource(text))
            }
        }
    }
}
