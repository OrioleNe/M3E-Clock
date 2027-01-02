package app.materialclock.ui.sheets

import app.materialclock.R
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import android.content.Intent
import android.content.ActivityNotFoundException
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.materialclock.BuildConfig

/**
 * The About section: the things an app needs before it can be given to somebody else.
 *
 * Every claim below is checkable against the APK rather than being a promise. That is the whole
 * standard this section is held to. The suite's rule is that *a stale privacy claim is worse than
 * none*, because it is the one thing a user has no way to verify for themselves. So:
 *
 *  - **No `INTERNET` permission**, and not in any merged dependency manifest either. That was
 *    checked, not assumed. An app without it cannot open a socket: the platform refuses, so this
 *    is enforced by Android rather than by the app's good behaviour. It is the only privacy claim
 *    worth making, because it is the only one that does not depend on trusting the developer.
 *  - Every other permission is listed with what it is actually for. A permission list the user has
 *    to interpret is not disclosure.
 *  - The bundled fonts are named with their licences, because two of them are redistributed
 *    binaries and that carries obligations.
 */
/** Where people can add or fix a translation. Opened in the browser. */
private const val CROWDIN_URL = "https://crowdin.com/project/m3e-clock"

@Composable
fun AboutRows() {
    var open by remember { mutableStateOf<AboutPage?>(null) }
    val context = LocalContext.current

    SectionLabel(stringResource(R.string.about_title))
    NavigateRow(
        title = stringResource(R.string.about_privacy),
        subtitle = stringResource(R.string.no_internet),
        onClick = { open = AboutPage.PRIVACY },
    )
    NavigateRow(
        title = stringResource(R.string.about_permissions),
        subtitle = stringResource(R.string.about_permissions_hint),
        onClick = { open = AboutPage.PERMISSIONS },
    )
    NavigateRow(
        title = stringResource(R.string.about_licences),
        subtitle = stringResource(R.string.about_licences_hint),
        onClick = { open = AboutPage.LICENCES },
    )
    NavigateRow(
        title = stringResource(R.string.about_translate_title),
        subtitle = stringResource(R.string.about_translate_hint),
        onClick = {
            // The browser does the networking; the app itself never holds the INTERNET permission.
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CROWDIN_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) {
            }
        },
    )
    Text(
        stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp),
    )

    open?.let { page ->
        AlertDialog(
            onDismissRequest = { open = null },
            confirmButton = { TextButton(shapes = androidx.compose.material3.ButtonDefaults.shapes(), onClick = { open = null }) { Text(stringResource(R.string.close)) } },
            title = { Text(stringResource(page.title)) },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    page.body.forEach {
                        Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
        )
    }
}

private enum class AboutPage(@StringRes val title: Int, val body: List<Int>) {

    PRIVACY(
        R.string.about_privacy,
        listOf(
            R.string.about_privacy_1,
            R.string.about_privacy_2,
            R.string.about_privacy_3,
            R.string.about_privacy_4,
            R.string.about_privacy_5,
            R.string.about_privacy_6,
        ),
    ),

    PERMISSIONS(
        R.string.about_permissions,
        listOf(
            R.string.about_perm_1,
            R.string.about_perm_2,
            R.string.about_perm_3,
            R.string.about_perm_4,
            R.string.about_perm_5,
            R.string.about_perm_6,
            R.string.about_perm_7,
            R.string.about_perm_8,
        ),
    ),

    LICENCES(
        R.string.about_licences,
        listOf(
            R.string.about_lic_1,
            R.string.about_lic_2,
            R.string.about_lic_3,
            R.string.about_lic_4,
            R.string.about_lic_5,
            R.string.about_lic_6,
        ),
    ),

}
