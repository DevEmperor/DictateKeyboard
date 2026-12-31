/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.app.settings.about

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.BuildConfig
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.settings.search.settingsSearchAnchor
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.WHATS_NEW_TOURS
import dev.patrickgold.florisboard.app.WhatsNewTourState
import dev.patrickgold.florisboard.clipboardManager
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.util.launchUrl
import dev.patrickgold.jetpref.datastore.ui.Preference
import org.florisboard.lib.android.stringRes
import org.florisboard.lib.compose.FlorisCanvasIcon
import org.florisboard.lib.compose.stringRes

@Composable
fun AboutScreen() = FlorisScreen {
    title = stringRes(R.string.about__title)

    val navController = LocalNavController.current
    val context = LocalContext.current
    val clipboardManager by context.clipboardManager()

    val appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    content {
        Column(
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 32.dp)
        ) {
            FlorisCanvasIcon(
                modifier = Modifier.requiredSize(64.dp),
                iconId = R.mipmap.app_icon,
                contentDescription = stringRes(R.string.app_name_full),
            )
            Text(
                text = stringRes(R.string.app_name_full),
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 16.dp),
            )
            Text(
                text = stringRes(R.string.about__made_by),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Preference(
            icon = Icons.Outlined.Info,
            modifier = Modifier.settingsSearchAnchor("about__version__title"),
            title = stringRes(R.string.about__version__title),
            summary = appVersion,
            onClick = {
                try {
                    clipboardManager.addNewPlaintext(appVersion)
                    Toast.makeText(context, R.string.about__version_copied__title, Toast.LENGTH_SHORT).show()
                } catch (e: Throwable) {
                    Toast.makeText(
                        context,
                        context.stringRes(R.string.about__version_copied__error, "error_message" to e.message),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
        )
        // A single "What's new" entry that opens a small version picker, so users on any prior version can
        // re-view every release's tour without cluttering the list. (Auto-show on update still jumps
        // straight to the updated version — see WhatsNewTour / pendingTourVersions.)
        var showWhatsNewPicker by remember { mutableStateOf(false) }
        Preference(
            icon = Icons.Default.AutoAwesome,
            modifier = Modifier.settingsSearchAnchor("about__whats_new__title"),
            title = stringRes(R.string.about__whats_new__title),
            summary = stringRes(R.string.about__whats_new__summary),
            onClick = { showWhatsNewPicker = true },
        )
        if (showWhatsNewPicker) {
            AlertDialog(
                onDismissRequest = { showWhatsNewPicker = false },
                title = { Text(stringRes(R.string.about__whats_new__title)) },
                text = {
                    // Newest first; the registry is ascending, so reverse for display.
                    Column {
                        WHATS_NEW_TOURS.reversed().forEach { tour ->
                            val versionLabel = tour.version.toString().substringBeforeLast(".0")
                            Text(
                                text = stringRes(R.string.about__whats_new__versioned)
                                    .replace("{version}", versionLabel),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showWhatsNewPicker = false
                                        WhatsNewTourState.open(tour.version)
                                    }
                                    .padding(vertical = 14.dp),
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showWhatsNewPicker = false }) {
                        Text(stringRes(R.string.action__cancel))
                    }
                },
            )
        }
        Preference(
            icon = Icons.Outlined.Apps,
            modifier = Modifier.settingsSearchAnchor("about__more_apps__title"),
            title = stringRes(R.string.about__more_apps__title),
            summary = stringRes(R.string.about__more_apps__summary),
            onClick = { navController.navigate(Routes.Settings.MoreApps) },
        )
        Preference(
            icon = Icons.Outlined.Public,
            modifier = Modifier.settingsSearchAnchor("about__website__title"),
            title = stringRes(R.string.about__website__title),
            summary = "dictatekeyboard.com",
            onClick = { context.launchUrl(R.string.florisboard__website_url) },
        )
        Preference(
            icon = Icons.Default.History,
            modifier = Modifier.settingsSearchAnchor("about__changelog__title"),
            title = stringRes(R.string.about__changelog__title),
            summary = stringRes(R.string.about__changelog__summary),
            onClick = { context.launchUrl(R.string.florisboard__changelog_url, "version" to BuildConfig.VERSION_NAME) },
        )
        Preference(
            icon = Icons.Default.Code,
            modifier = Modifier.settingsSearchAnchor("about__repository__title"),
            title = stringRes(R.string.about__repository__title),
            summary = stringRes(R.string.about__repository__summary),
            onClick = { context.launchUrl(R.string.florisboard__repo_url) },
        )
        Preference(
            icon = Icons.Default.CallSplit,
            modifier = Modifier.settingsSearchAnchor("about__based_on_floris__title"),
            title = stringRes(R.string.about__based_on_floris__title),
            summary = stringRes(R.string.about__based_on_floris__summary),
            onClick = { context.launchUrl(R.string.florisboard__upstream_repo_url) },
        )
        Preference(
            icon = Icons.Outlined.Email,
            modifier = Modifier.settingsSearchAnchor("about__feedback__title"),
            title = stringRes(R.string.about__feedback__title),
            summary = stringRes(R.string.about__feedback__summary),
            onClick = {
                val email = context.stringRes(R.string.about__feedback__email)
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, context.stringRes(R.string.about__feedback__subject))
                }
                try {
                    context.startActivity(intent)
                } catch (e: Throwable) {
                    Toast.makeText(context, email, Toast.LENGTH_LONG).show()
                }
            },
        )
        Preference(
            icon = Icons.Outlined.BugReport,
            modifier = Modifier.settingsSearchAnchor("about__report__title"),
            title = stringRes(R.string.about__report__title),
            summary = stringRes(R.string.about__report__summary),
            onClick = { navController.navigate(Routes.Settings.ReportProblem) },
        )
        Preference(
            icon = Icons.Outlined.Policy,
            modifier = Modifier.settingsSearchAnchor("about__privacy_policy__title"),
            title = stringRes(R.string.about__privacy_policy__title),
            summary = stringRes(R.string.about__privacy_policy__summary),
            onClick = { context.launchUrl(R.string.florisboard__privacy_policy_url) },
        )
        Preference(
            icon = Icons.Outlined.Description,
            modifier = Modifier.settingsSearchAnchor("about__project_license__title"),
            title = stringRes(R.string.about__project_license__title),
            summary = stringRes(R.string.about__project_license__summary, "license_name" to "Apache 2.0"),
            onClick = { navController.navigate(Routes.Settings.ProjectLicense) },
        )
        Preference(
            icon = Icons.Outlined.Description,
            title = stringRes(id = R.string.about__third_party_licenses__title),
            summary = stringRes(id = R.string.about__third_party_licenses__summary),
            onClick = { navController.navigate(Routes.Settings.ThirdPartyLicenses) },
        )
        Preference(
            icon = Icons.Outlined.Description,
            modifier = Modifier.settingsSearchAnchor("about__data_attributions__title"),
            title = stringRes(id = R.string.about__data_attributions__title),
            summary = stringRes(id = R.string.about__data_attributions__summary),
            onClick = { navController.navigate(Routes.Settings.DataAttributions) },
        )
    }
}
