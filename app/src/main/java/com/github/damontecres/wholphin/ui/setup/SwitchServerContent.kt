package com.github.damontecres.wholphin.ui.setup

import com.github.damontecres.wholphin.ui.theme.ExpressiveTokens
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.theme.expressiveScale
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import android.Manifest
import android.content.res.Resources
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.CircularProgress
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.components.EditTextBox
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.ListItemWrapper
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.components.isPhoneLayout
import com.github.damontecres.wholphin.ui.dimBehindDialog
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.preferences.glassListItemColors
import com.github.damontecres.wholphin.ui.preferences.glassListItemScale
import com.github.damontecres.wholphin.ui.preferences.glassListItemShape
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import org.jellyfin.sdk.model.ServerVersion
import timber.log.Timber

@Composable
fun SwitchServerContent(
    modifier: Modifier = Modifier,
    viewModel: SwitchServerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) {
        viewModel.init()
    }

    // On Android 17+ the local-network permission is needed before LAN discovery can run.
    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { _ -> }
    LaunchedEffect(state.loading) {
        if (state.loading == LoadingState.Success && !viewModel.hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }

    when (val st = state.loading) {
        is LoadingState.Error -> ErrorMessage(st, modifier)

        LoadingState.Loading,
        LoadingState.Pending,
        -> LoadingPage(modifier)

        LoadingState.Success -> SwitchServerContentInternal(state, viewModel, modifier)
    }
}

@Composable
private fun SwitchServerContentInternal(
    state: SwitchServerState,
    viewModel: SwitchServerViewModel,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val focusRequesters =
        remember(state.servers.size) { List(state.servers.size + 1) { FocusRequester() } }
    var showAddServer by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf<JellyfinServer?>(null) }
    var focusedIndex by rememberInt(0)
    val glass = LocalLiquidGlass.current
    val expressive = LocalMaterialExpressive.current
    val phone = isPhoneLayout()
    Box(
        modifier = modifier.dimBehindDialog(showAddServer || showDeleteDialog != null),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement =
                Arrangement.spacedBy(
                    when {
                        glass -> 20.dp
                        expressive -> 24.dp
                        else -> 28.dp
                    },
                ),
            modifier =
                when {
                    glass -> {
                        Modifier
                            .fillMaxWidth(if (phone) 0.94f else 0.58f)
                            .align(Alignment.Center)
                            .glassSurface(
                                shape = GlassTokens.panelShape,
                                tint = GlassTokens.sheetTint,
                                scrim = GlassTokens.SHEET_SCRIM,
                                elevation = GlassTokens.dialogElevation,
                            ).padding(horizontal = 32.dp, vertical = 28.dp)
                    }

                    expressive -> {
                        Modifier
                            .then(if (phone) Modifier.fillMaxWidth(0.96f) else Modifier.fillMaxWidth(0.62f))
                            .align(Alignment.Center)
                            .expressiveEnter(fromScale = 0.94f)
                            .clip(ExpressiveTokens.panelShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant, ExpressiveTokens.panelShape)
                            .padding(horizontal = 32.dp, vertical = 28.dp)
                    }

                    else -> {
                        Modifier
                            .fillMaxWidth()
                            // Center the content like the Select User screen
                            .align(Alignment.Center)
                            .padding(16.dp)
                    }
                },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (glass) 4.dp else 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.select_server),
                    style = if (glass) GlassType.pageTitle else MaterialTheme.typography.displaySmall,
                    color = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
                )
                if (glass) {
                    // A quiet line of context under the title instead of an invisible spacer
                    // pretending the screens are aligned: these pages are never on screen at the
                    // same time, so what matters is that each one reads on its own.
                    Text(
                        text = stringResource(R.string.select_server_summary),
                        style = GlassType.meta.copy(color = Color.White.copy(alpha = 0.62f)),
                        color = Color.White.copy(alpha = 0.62f),
                    )
                } else if (expressive) {
                    Text(
                        text = stringResource(R.string.select_server_summary),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                state.autoSearchStatus?.let { status ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.servers.isEmpty()) {
                            CircularProgress(Modifier.size(18.dp))
                        }
                        Text(
                            text = status,
                            style =
                                when {
                                    glass -> GlassType.meta
                                    expressive -> MaterialTheme.typography.bodyMedium
                                    else -> MaterialTheme.typography.bodyMedium
                                },
                            color =
                                when {
                                    glass -> Color.White.copy(alpha = 0.72f)
                                    expressive -> MaterialTheme.colorScheme.onSurfaceVariant
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    }
                }
            }

            // Horizontal scrollable list of server icons - centered
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val focusRequester = remember { FocusRequester() }
                val firstServerFocus = remember { FocusRequester() }
                LaunchedEffect(state.loading) {
                    val state = state
                    when (state.loading) {
                        is LoadingState.Error,
                        LoadingState.Loading,
                        LoadingState.Pending,
                        -> Unit

                        LoadingState.Success -> focusRequesters.firstOrNull()?.tryRequestFocus()
                    }
                }
                LazyRow(
                    horizontalArrangement =
                        Arrangement.spacedBy(
                            when {
                                glass -> GlassTokens.profileGap
                                expressive -> 20.dp
                                else -> 24.dp
                            },
                        ),
                    contentPadding =
                        PaddingValues(
                            horizontal = if (glass) 4.dp else 48.dp,
                            vertical = if (expressive) 16.dp else 8.dp,
                        ),
                    modifier =
                        Modifier
                            .wrapContentWidth()
                            .focusRestorer(firstServerFocus)
                            .focusRequester(focusRequester),
                ) {
                    itemsIndexed(state.servers) { index, server ->
                        ServerIconCard(
                            server = server.server,
                            connectionStatus = server.status,
                            serverVersionSupported = server.versionSupported,
                            isCurrentServer = false, // TODO: Determine current server if needed
                            onClick = {
                                when (server.status) {
                                    is ServerConnectionStatus.Success -> {
                                        viewModel.switchServer(server.server)
                                    }

                                    ServerConnectionStatus.Pending -> {
                                        // Do nothing while pending
                                    }

                                    is ServerConnectionStatus.Error -> {
                                        viewModel.testServer(server.server)
                                    }
                                }
                            },
                            onLongClick = {
                                showDeleteDialog = server.server
                            },
                            allowDelete = true,
                            modifier =
                                Modifier
                                    .onFocusChanged {
                                        if (it.isFocused) focusedIndex = index
                                    }.focusRequester(focusRequesters[index]),
                        )
                    }
                    // Add Server card - always rightmost
                    item {
                        AddServerCard(
                            onClick = { showAddServer = true },
                            modifier =
                                Modifier
                                    .onFocusChanged {
                                        if (it.isFocused) focusedIndex = -1
                                    }.focusRequester(focusRequesters.last()),
                        )
                    }
                }
            }
            if (!glass) {
                // Non-focusable spacer to mirror the space occupied by the "Switch Servers" button
                Spacer(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                    // approximate TV button height
                )
            }
        }

        val errorMessage =
            remember(resources, focusedIndex, state.servers) {
                val server = state.servers.getOrNull(focusedIndex)
                serverErrorMessage(server, resources)
            }
        val expressiveSwitch = LocalMaterialExpressive.current
        val switchSlide = expressiveSpatialSpec<IntOffset>()
        val switchFade = expressiveEffectsSpec<Float>()
        AnimatedContent(
            targetState = errorMessage,
            transitionSpec = {
                if (expressiveSwitch) {
                    (slideInVertically(animationSpec = switchSlide) { it / 2 } + fadeIn(animationSpec = switchFade))
                        .togetherWith(slideOutVertically(animationSpec = switchSlide) { it } + fadeOut(animationSpec = switchFade))
                } else {
                    slideInVertically { it / 2 } togetherWith slideOutVertically { it }
                }
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
        ) { message ->
            SwitchErrorMessage(message ?: "")
        }

        // Delete server dialog
        showDeleteDialog?.let { server ->
            DialogPopup(
                showDialog = true,
                title = server.name ?: server.url,
                dialogItems =
                    listOf(
                        DialogItem(
                            stringResource(R.string.switch_servers),
                            R.string.fa_arrow_left_arrow_right,
                        ) {
                            viewModel.switchServer(server)
                            showDeleteDialog = null
                        },
                        DialogItem(
                            stringResource(R.string.delete),
                            Icons.Default.Delete,
                            Color.Red.copy(alpha = .8f),
                        ) {
                            viewModel.removeServer(server)
                            showDeleteDialog = null
                        },
                    ),
                onDismissRequest = { showDeleteDialog = null },
                dismissOnClick = true,
                properties = DialogProperties(),
                elevation = 5.dp,
            )
        }

        if (showAddServer) {
            AddServerDialog(
                onDismissRequest = { showAddServer = false },
                viewModel = viewModel,
            )
        }
    }
}

@Composable
private fun AddServerDialog(
    onDismissRequest: () -> Unit,
    viewModel: SwitchServerViewModel,
) {
    val state by viewModel.state.collectAsState()
    var showEnterAddress by remember { mutableStateOf(false) }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { isGranted ->
            if (isGranted) {
                viewModel.discoverServers()
            } else {
                showEnterAddress = true
            }
        }

    LaunchedEffect(Unit) {
        viewModel.clearAddServerState()
        if (!showEnterAddress) {
            if (viewModel.hasPermission) {
                viewModel.discoverServers()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
                permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                Timber.w(
                    "No ACCESS_LOCAL_NETWORK permission, but API <%s: %s",
                    Build.VERSION_CODES.CINNAMON_BUN,
                    Build.VERSION.SDK_INT,
                )
            }
        }
    }

    val buttonFocusRequester = remember { FocusRequester() }

    // Default focus to first discovered server if available
    LaunchedEffect(showEnterAddress) {
        if (!showEnterAddress) {
            buttonFocusRequester.tryRequestFocus()
        }
    }

    BasicDialog(
        onDismissRequest = {
            showEnterAddress = false
            viewModel.clearAddServerState()
            onDismissRequest.invoke()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        elevation = 10.dp,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .padding(16.dp)
                    .then(if (isPhoneLayout()) Modifier.fillMaxWidth(.94f) else Modifier.fillMaxWidth(.4f))
                    .then(if (isPhoneLayout()) Modifier.verticalScroll(rememberScrollState()) else Modifier),
        ) {
            if (!showEnterAddress) {
                // Show discovered servers first
                Text(
                    text = stringResource(R.string.discovered_servers),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                if (state.discoveredServers.isEmpty()) {
                    Text(
                        text = stringResource(R.string.searching),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                    ) {
                        items(
                            state.discoveredServers.size,
                            key = { state.discoveredServers[it].url },
                        ) { index ->
                            val server = state.discoveredServers[index]
                            val focusRequester = remember { FocusRequester() }
                            val interactionSource = remember { MutableInteractionSource() }
                            val expressive = LocalMaterialExpressive.current
                            LaunchedEffect(Unit) { if (index == 0) focusRequester.tryRequestFocus() }

                            ListItemWrapper(
                                dense = false,
                                enabled = true,
                                selected = false,
                                headlineContent = {
                                    Text(
                                        text =
                                            server.name?.ifBlank { null }
                                                ?: server.url,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = server.url,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                },
                                onClick = {
                                    viewModel.addServer(server.url, showToast = true)
                                },
                                colors = glassListItemColors(),
                                shape = glassListItemShape(),
                                scale = glassListItemScale(),
                                interactionSource = interactionSource,
                                modifier =
                                    Modifier
                                        .focusRequester(focusRequester)
                                        .then(
                                            if (expressive) {
                                                Modifier.expressiveScale(
                                                    interactionSource = interactionSource,
                                                    focusedScale = 1.03f,
                                                    pressedScale = 0.98f,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                            )
                        }
                    }
                }

                TextButton(
                    onClick = {
                        showEnterAddress = true
                    },
                    modifier =
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .focusRequester(buttonFocusRequester),
                ) {
                    Text(text = stringResource(R.string.enter_server_address))
                }
            } else {
                // Show enter server address form
                val addServerState = state.addServerState
                var url by remember { mutableStateOf("") }
                val submit = {
                    viewModel.addServer(url, showToast = false)
                }
                val textBoxFocusRequester = remember { FocusRequester() }

                LaunchedEffect(Unit) {
                    textBoxFocusRequester.tryRequestFocus()
                }
                LaunchedEffect(url) {
                    viewModel.clearAddServerState()
                }

                Text(
                    text = stringResource(R.string.enter_server_url),
                )
                EditTextBox(
                    value = url,
                    onValueChange = { url = it },
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onGo = { submit.invoke() },
                        ),
                    modifier =
                        Modifier
                            .testTag("server_url_text")
                            .focusRequester(textBoxFocusRequester)
                            .fillMaxWidth(),
                )
                when (val st = addServerState) {
                    is LoadingState.Error -> {
                        Text(
                            text =
                                st.message ?: st.exception?.localizedMessage
                                    ?: "An error occurred",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    else -> {}
                }
                TextButton(
                    onClick = { submit.invoke() },
                    enabled = url.isNotNullOrBlank() && addServerState != LoadingState.Loading,
                    modifier = Modifier,
                ) {
                    if (addServerState == LoadingState.Loading) {
                        CircularProgress(Modifier.size(32.dp))
                    } else {
                        Text(text = stringResource(R.string.submit))
                    }
                }
            }
        }
    }
}

fun serverErrorMessage(
    server: ServerState?,
    resources: Resources,
): String? =
    if (server == null || server.status == ServerConnectionStatus.Pending) {
        null
    } else if (server.status is ServerConnectionStatus.Success) {
        resources.serverSupportedMessage(
            server.versionSupported,
            server.status.systemInfo.version
                ?.let { ServerVersion.fromString(it) },
        )
    } else if (server.status is ServerConnectionStatus.Error) {
        server.status.message
    } else {
        resources.serverSupportedMessage(
            server.versionSupported,
            null,
        )
    }

@Composable
fun BoxScope.SwitchErrorMessage(message: String?) {
    message?.let {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, end = 32.dp, bottom = 32.dp)
                    .align(Alignment.BottomCenter),
        )
    }
}
