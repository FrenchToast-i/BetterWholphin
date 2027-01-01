package com.github.damontecres.wholphin.ui.setup

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.ui.components.CircularProgress
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.util.LoadingState
import timber.log.Timber

private const val RELEASES_PAGE_URL =
    "https://github.com/FrenchToast-i/BetterWholphin/releases/latest"

/**
 * Small update check on the profile picker, so a viewer can update without finding Settings.
 *
 * It checks once when the picker opens, then shows either a quiet "up to date" line or a clear
 * offer with a one-tap download/install action. The full update page in Settings is unchanged.
 */
@Composable
fun SwitchUserUpdateSection(
    modifier: Modifier = Modifier,
    viewModel: UpdateViewModel = hiltViewModel(),
) {
    if (!UpdateChecker.ACTIVE) return

    LaunchedEffect(Unit) {
        val current = viewModel.state.value
        if (current.loading is LoadingState.Pending && current.release == null) {
            viewModel.init()
        }
    }

    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val expressive = LocalMaterialExpressive.current

    var permissions by remember { mutableStateOf(viewModel.updater.hasPermissions()) }
    var canInstallPackages by remember { mutableStateOf(viewModel.updater.canInstallPackages()) }
    // The viewer leaves for the system "Install unknown apps" screen and comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canInstallPackages = viewModel.updater.canInstallPackages()
    }
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { isGranted: Boolean ->
            if (isGranted) {
                permissions = true
            }
        }

    val release = state.release
    val updateAvailable =
        release != null && release.version.isGreaterThan(viewModel.currentVersion)

    val strongColor =
        if (expressive) MaterialTheme.colorScheme.onBackground else Color.White
    val quietColor =
        if (expressive) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            Color.White.copy(alpha = 0.66f)
        }

    fun openDownloadPage() {
        val url = release?.downloadUrl?.takeIf { it.isNotBlank() } ?: RELEASES_PAGE_URL
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (ex: Exception) {
            Timber.w(ex, "Could not open the download page")
            Toast.makeText(context, "Could not open the download page", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            state.downloading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgress(Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.downloading),
                        style =
                            if (expressive) {
                                MaterialTheme.typography.bodyMedium
                            } else {
                                GlassType.settingsSummary
                            },
                        color = quietColor,
                    )
                }
            }

            state.loading is LoadingState.Loading ||
                state.loading is LoadingState.Pending -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgress(Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.checking_for_updates),
                        style =
                            if (expressive) {
                                MaterialTheme.typography.bodyMedium
                            } else {
                                GlassType.settingsSummary
                            },
                        color = quietColor,
                    )
                }
            }

            updateAvailable && release != null -> {
                if (state.loading is LoadingState.Error) {
                    // The check found an update but the download failed: offer a retry and
                    // the browser download page.
                    Text(
                        text = stringResource(R.string.update_download_failed),
                        style =
                            if (expressive) {
                                MaterialTheme.typography.bodyMedium
                            } else {
                                GlassType.settingsSummary
                            },
                        color = quietColor,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            stringRes =
                                if (!canInstallPackages) {
                                    R.string.allow_app_installs
                                } else {
                                    R.string.download_and_update
                                },
                            onClick = {
                                when {
                                    !permissions ->
                                        launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                    !canInstallPackages ->
                                        viewModel.updater.openInstallPermissionSettings()
                                    else -> viewModel.installRelease(release)
                                }
                            },
                            glassFilled = true,
                        )
                        TextButton(
                            stringRes = R.string.open_download_page,
                            onClick = { openDownloadPage() },
                            glassFilled = true,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.update_available_version, release.version.toString()),
                        style =
                            if (expressive) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                GlassType.sectionTitle
                            },
                        color = strongColor,
                    )
                    if (!canInstallPackages) {
                        Text(
                            text = stringResource(R.string.update_install_permission_needed),
                            style =
                                if (expressive) {
                                    MaterialTheme.typography.bodyMedium
                                } else {
                                    GlassType.settingsSummary
                                },
                            color =
                                if (expressive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color(0xFFFFC46B)
                                },
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (release.downloadUrl.isNullOrBlank()) {
                            // No in-app APK in this release: send the viewer to the browser.
                            TextButton(
                                stringRes = R.string.open_download_page,
                                onClick = { openDownloadPage() },
                                glassFilled = true,
                            )
                        } else {
                            TextButton(
                                stringRes =
                                    if (!canInstallPackages) {
                                        R.string.allow_app_installs
                                    } else {
                                        R.string.download_and_update
                                    },
                                onClick = {
                                    when {
                                        !permissions ->
                                            launcher.launch(
                                                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                            )

                                        !canInstallPackages ->
                                            viewModel.updater.openInstallPermissionSettings()

                                        else -> viewModel.installRelease(release)
                                    }
                                },
                                glassFilled = true,
                            )
                        }
                    }
                }
            }

            state.loading is LoadingState.Error -> {
                Text(
                    text = stringResource(R.string.update_check_failed),
                    style =
                        if (expressive) {
                            MaterialTheme.typography.bodyMedium
                        } else {
                            GlassType.settingsSummary
                        },
                    color = quietColor,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        stringRes = R.string.check_for_updates,
                        onClick = { viewModel.init() },
                        glassFilled = true,
                    )
                    TextButton(
                        stringRes = R.string.open_download_page,
                        onClick = { openDownloadPage() },
                        glassFilled = true,
                    )
                }
            }

            else -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.up_to_date_version, viewModel.currentVersion.toString()),
                        style =
                            if (expressive) {
                                MaterialTheme.typography.bodyMedium
                            } else {
                                GlassType.settingsSummary
                            },
                        color = quietColor,
                    )
                    TextButton(
                        stringRes = R.string.check_for_updates,
                        onClick = { viewModel.init() },
                        contentHeight = 30.dp,
                        glassFilled = true,
                    )
                }
            }
        }
    }

    if (state.downloading) {
        val bytesDownloaded by viewModel.bytesDownloaded.collectAsState(0L)
        DownloadDialog(
            contentLength = state.contentLength,
            bytesDownloaded = bytesDownloaded,
            onDismissRequest = { viewModel.cancelDownload() },
        )
    }
}
