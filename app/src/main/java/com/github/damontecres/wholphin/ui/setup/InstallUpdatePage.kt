package com.github.damontecres.wholphin.ui.setup

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.surfaceColorAtElevation
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.DownloadCallback
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.Release
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.ui.OneTimeLaunchedEffect
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.CircularProgress
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.dimBehindDialog
import com.github.damontecres.wholphin.ui.formatBytes
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.Version
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel
    @Inject
    constructor(
        private val userPreferencesService: UserPreferencesService,
        val updater: UpdateChecker,
        val navigationManager: NavigationManager,
    ) : ViewModel(),
        DownloadCallback {
        private val _state = MutableStateFlow(InstallUpdateState())
        val state: StateFlow<InstallUpdateState> = _state

        private val _bytesDownloaded = MutableStateFlow(0L)
        val bytesDownloaded: StateFlow<Long> = _bytesDownloaded

        val currentVersion = updater.getInstalledVersion()

        fun init() {
            _state.update { it.copy(loading = LoadingState.Loading) }
            viewModelScope.launchIO {
                val updateUrl = userPreferencesService.getCurrent().appPreferences.updateUrl
                try {
                    val release = updater.getLatestRelease(updateUrl)
                    _state.update {
                        it.copy(
                            loading = LoadingState.Success,
                            release = release,
                            contentLength = -1L,
                        )
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error fetching release from %s", updateUrl)
                    _state.update { it.copy(loading = LoadingState.Error(ex)) }
                }
            }
        }

        private var downloadJob: Job? = null

        fun installRelease(release: Release) {
            downloadJob =
                viewModelScope.launchIO {
                    try {
                        _bytesDownloaded.value = 0L
                        _state.update { it.copy(downloading = true) }
                        updater.installRelease(release, this@UpdateViewModel)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error downloading")
                        _state.update { it.copy(loading = LoadingState.Error(ex)) }
                    } finally {
                        _state.update { it.copy(downloading = false) }
                    }
                }
        }

        fun cancelDownload() {
            viewModelScope.launchIO {
                downloadJob?.cancel()
                _state.update {
                    it.copy(
                        downloading = false,
                        contentLength = -1L,
                    )
                }
            }
        }

        override fun contentLength(contentLength: Long) {
            _state.update { it.copy(contentLength = contentLength) }
        }

        override fun bytesDownloaded(bytes: Long) {
            _bytesDownloaded.value = bytes
        }
    }

data class InstallUpdateState(
    val loading: LoadingState = LoadingState.Pending,
    val downloading: Boolean = false,
    val release: Release? = null,
    val contentLength: Long = -1L,
)

@Composable
fun InstallUpdatePage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: UpdateViewModel = hiltViewModel(),
) {
    OneTimeLaunchedEffect { viewModel.init() }

    val state by viewModel.state.collectAsState()
    var permissions by remember { mutableStateOf(viewModel.updater.hasPermissions()) }
    var canInstallPackages by remember { mutableStateOf(viewModel.updater.canInstallPackages()) }
    // The viewer leaves for the system "Install unknown apps" screen and comes back, so the
    // answer has to be re-read or the page keeps insisting the install is blocked.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canInstallPackages = viewModel.updater.canInstallPackages()
    }
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { isGranted: Boolean ->
            if (isGranted) {
                permissions = true
            } else {
                // TODO
            }
        }
    when (val st = state.loading) {
        is LoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        LoadingState.Loading,
        LoadingState.Pending,
        -> {
            LoadingPage(modifier)
        }

        LoadingState.Success -> {
            val release = state.release
            if (release != null) {
                InstallUpdatePageContent(
                    currentVersion = viewModel.currentVersion,
                    release = release,
                    onInstallRelease = {
                        when {
                            !permissions ->
                                launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            !canInstallPackages -> viewModel.updater.openInstallPermissionSettings()
                            else -> viewModel.installRelease(release)
                        }
                    },
                    needsInstallPermission = !canInstallPackages,
                    onCancel = {
                        viewModel.navigationManager.goBack()
                    },
                    modifier = modifier.dimBehindDialog(state.downloading),
                )
            } else {
                Text(
                    text = "No release found! Check the update URL.",
                )
            }
            if (state.downloading) {
                val bytesDownloaded by viewModel.bytesDownloaded.collectAsState(0L)
                DownloadDialog(
                    contentLength = state.contentLength,
                    bytesDownloaded = bytesDownloaded,
                    onDismissRequest = {
                        viewModel.cancelDownload()
                    },
                )
            }
        }
    }
}

@Composable
fun InstallUpdatePageContent(
    currentVersion: Version,
    release: Release,
    onInstallRelease: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    needsInstallPermission: Boolean = false,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier,
    ) {
        val scrollAmount = 100f
        val columnState = rememberLazyListState()
        val scope = rememberCoroutineScope()

        fun scroll(reverse: Boolean = false) {
            scope.launch(ExceptionHandler()) {
                columnState.scrollBy(if (reverse) -scrollAmount else scrollAmount)
            }
        }
        val glass = LocalLiquidGlass.current
        val expressive = LocalMaterialExpressive.current
        val columnInteractionSource = remember { MutableInteractionSource() }
        val columnFocused by columnInteractionSource.collectIsFocusedAsState()
        val targetColumnColor =
            when {
                glass && columnFocused -> MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
                glass -> MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                columnFocused -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        val columnColor by
            androidx.compose.animation.animateColorAsState(
                targetValue =
                    if (expressive && !glass) {
                        targetColumnColor
                    } else if (columnFocused) {
                        MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
                    } else {
                        MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                    },
                animationSpec =
                    if (expressive) {
                        expressiveEffectsSpec()
                    } else {
                        androidx.compose.animation.core.snap()
                    },
                label = "updateNotesBackground",
            )
        val panelShape = if (expressive && !glass) ExpressiveTokens.panelShape else RoundedCornerShape(16.dp)
        LazyColumn(
            state = columnState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .focusable(interactionSource = columnInteractionSource)
                    .fillMaxHeight()
                    .fillMaxWidth(.6f)
                    .then(
                        if (expressive && !glass) {
                            Modifier
                                .expressiveEnter(fromScale = 0.96f)
                                .expressiveScale(
                                    interactionSource = columnInteractionSource,
                                    focusedScale = 1.015f,
                                    pressedScale = 1f,
                                )
                        } else {
                            Modifier
                        },
                    ).ifElse(
                        glass,
                        Modifier.glassSurface(
                            shape = GlassTokens.panelShape,
                            tint = if (columnFocused) Color.Black.copy(alpha = 0.30f) else Color.Transparent,
                            scrim = 0.35f,
                        ),
                        Modifier.background(columnColor, shape = panelShape),
                    ).onKeyEvent {
                        if (it.type == KeyEventType.KeyUp) {
                            return@onKeyEvent false
                        }
                        if (it.key == Key.DirectionDown) {
                            scroll(false)
                            return@onKeyEvent true
                        }
                        if (it.key == Key.DirectionUp) {
                            scroll(true)
                            return@onKeyEvent true
                        }
                        return@onKeyEvent false
                    },
        ) {
            item {
                ReleaseNotes(release)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterVertically)
                    .then(
                        if (expressive && !glass) {
                            Modifier.expressiveEnter(fromScale = 0.94f, delayMillis = 80)
                        } else {
                            Modifier
                        },
                    ).ifElse(
                        glass,
                        Modifier.glassSurface(shape = GlassTokens.panelShape, scrim = 0.35f),
                        Modifier.background(
                            if (expressive) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
                            },
                            shape = panelShape,
                        ),
                    ).padding(if (expressive && !glass) 24.dp else 16.dp),
        ) {
            Text(
                text = stringResource(R.string.update_available),
                style = MaterialTheme.typography.displaySmall,
                color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$currentVersion => " + release.version.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
            )
            if (needsInstallPermission) {
                Text(
                    text = stringResource(R.string.update_install_permission_needed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (glass) Color(0xFFFFC46B) else MaterialTheme.colorScheme.error,
                )
            }
            TextButton(
                stringRes =
                    if (needsInstallPermission) {
                        R.string.allow_app_installs
                    } else {
                        R.string.download_and_update
                    },
                onClick = onInstallRelease,
                glassFilled = glass,
            )
            TextButton(
                stringRes = R.string.cancel,
                onClick = onCancel,
                glassFilled = glass,
            )
        }
    }
}

@Composable
fun ReleaseNotes(
    release: Release,
    modifier: Modifier = Modifier,
) {
    Markdown(
        content = release.content,
        typography =
            markdownTypography(
                h1 = MaterialTheme.typography.headlineLarge,
                h2 = MaterialTheme.typography.headlineMedium,
                h3 = MaterialTheme.typography.headlineSmall,
                text = MaterialTheme.typography.bodySmall,
                code = MaterialTheme.typography.bodySmall,
            ),
        modifier = modifier,
    )
}

@Composable
fun DownloadDialog(
    contentLength: Long,
    bytesDownloaded: Long,
    onDismissRequest: () -> Unit,
) {
    val progress =
        if (contentLength > 0) {
            bytesDownloaded.toFloat() / contentLength
        } else {
            null
        }
    BasicDialog(
        onDismissRequest = onDismissRequest,
        elevation = 6.dp,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier,
            ) {
                Text(
                    text = stringResource(R.string.downloading),
                    fontSize = 24.sp,
                    color = if (LocalLiquidGlass.current) Color.White else MaterialTheme.colorScheme.onSurface,
                )
                if (progress != null) {
                    if (LocalMaterialExpressive.current) {
                        @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                        CircularWavyProgressIndicator(
                            progress = { progress },
                            color = MaterialTheme.colorScheme.primary,
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .padding(8.dp),
                        )
                    } else {
                        CircularProgressIndicator(
                            progress = { progress },
                            color = MaterialTheme.colorScheme.border,
                            modifier =
                                Modifier
                                    .size(48.dp)
                                    .padding(8.dp),
                        )
                    }
                } else {
                    CircularProgress(
                        modifier =
                            Modifier
                                .size(48.dp)
                                .padding(8.dp),
                    )
                }
            }
            if (progress != null) {
                val bytes = formatBytes(bytesDownloaded)
                val size = formatBytes(contentLength)
                Text(
                    text = "$bytes / $size",
                    fontSize = 18.sp,
                    color = if (LocalLiquidGlass.current) Color.White else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun InstallUpdatePageContentPreview() {
    WholphinTheme {
        InstallUpdatePageContent(
            currentVersion = Version.fromString("v0.4.0"),
            release =
                Release(
                    version = Version.fromString("v0.5.3"),
                    downloadUrl = "https://url",
                    publishedAt = null,
                    body =
                        "## Header 2\n" +
                            "Lorem ipsum dolor sit amet consectetur adipiscing elit. Quisque faucibus " +
                            "ex sapien vitae pellentesque sem placerat. In id cursus mi pretium " +
                            "tellus duis convallis. Tempus leo eu aenean sed diam urna tempor. " +
                            "Pulvinar vivamus fringilla lacus nec metus bibendum egestas. " +
                            "Iaculis massa nisl malesuada lacinia integer nunc posuere. " +
                            "Ut hendrerit semper vel class aptent taciti sociosqu. Ad litora " +
                            "torquent per conubia nostra inceptos himenaeos.\n\n" +
                            "### Header 3\n" +
                            "Lorem ipsum dolor sit amet consectetur adipiscing elit. Quisque faucibus " +
                            "ex sapien vitae pellentesque sem placerat. In id cursus mi pretium " +
                            "tellus duis convallis. Tempus leo eu aenean sed diam urna tempor. " +
                            "Pulvinar vivamus fringilla lacus nec metus bibendum egestas. " +
                            "Iaculis massa nisl malesuada lacinia integer nunc posuere. " +
                            "Ut hendrerit semper vel class aptent taciti sociosqu. Ad litora " +
                            "torquent per conubia nostra inceptos himenaeos.",
                    notes = listOf(),
                ),
            onInstallRelease = {},
            onCancel = {},
        )
    }
}
