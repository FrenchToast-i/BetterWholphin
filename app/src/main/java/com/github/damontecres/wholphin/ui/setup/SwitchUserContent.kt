package com.github.damontecres.wholphin.ui.setup

import com.github.damontecres.wholphin.ui.components.isPhoneLayout

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.CircularProgress
import com.github.damontecres.wholphin.ui.components.EditTextBox
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.TextButton
import com.github.damontecres.wholphin.ui.dimBehindDialog
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEnter
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.launch

@Composable
fun SwitchUserContent(
    server: JellyfinServer,
    modifier: Modifier = Modifier,
    viewModel: SwitchUserViewModel =
        hiltViewModel<SwitchUserViewModel, SwitchUserViewModel.Factory>(
            creationCallback = { it.create(server) },
        ),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        viewModel.init()
    }

    val state by viewModel.state.collectAsState()

    val currentUser by viewModel.serverRepository.currentUserFlow.collectAsState(null)
    var showAddUser by remember { mutableStateOf(false) }
    var addUser by remember(server) { mutableStateOf<JellyfinUser?>(null) }
    var username by remember(addUser) { mutableStateOf(addUser?.name ?: "") }

    fun showAddUserDialog(user: JellyfinUser?) {
        addUser = user
        showAddUser = true
    }

    fun hideAddUserDialog() {
        addUser = null
        showAddUser = false
    }

    fun trySwitchUser(user: JellyfinUser) {
        val result = viewModel.trySwitchUser(user)
        scope.launch {
            when (val r = result.await()) {
                is SwitchUserResult.Error -> {
                    Toast.makeText(context, r.errorMessage, Toast.LENGTH_LONG).show()
                    if (r.showLogin) {
                        showAddUserDialog(user)
                    }
                }

                SwitchUserResult.Success -> {
                    // no-op, view model will navigate
                }
            }
        }
    }

    LaunchedEffect(state.switchUserState) {
        if (!showAddUser) {
            when (val s = state.switchUserState) {
                is LoadingState.Error -> {
                    val msg = s.message ?: s.exception?.localizedMessage
                    Toast.makeText(context, "Error: $msg", Toast.LENGTH_LONG).show()
                }

                else -> {}
            }
        }
    }
    var switchUserWithPin by remember { mutableStateOf<JellyfinUser?>(null) }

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
            val expressive = LocalMaterialExpressive.current
            val resources = LocalResources.current
            val message =
                remember(resources, state.serverVersionSupported) {
                    resources.serverSupportedMessage(
                        state.serverVersionSupported,
                        state.serverVersion,
                    )
                }
            val phone = isPhoneLayout()
            val userListContent: @Composable (Modifier) -> Unit = { listModifier ->
                UserList(
                    users = state.users,
                    currentUser = currentUser,
                    onSwitchUser = { user ->
                        if (user.accessToken == null || user.requireLogin) {
                            showAddUserDialog(user)
                        } else if (user.hasPin) {
                            switchUserWithPin = user
                        } else {
                            trySwitchUser(user)
                        }
                    },
                    onAddUser = {
                        showAddUserDialog(null)
                    },
                    onRemoveUser = { user ->
                        viewModel.removeUser(user)
                    },
                    onSwitchServer = {
                        viewModel.setupNavigationManager.navigateTo(
                            SetupDestination.ServerList,
                        )
                    },
                    modifier = listModifier,
                )
            }
            Box(
                modifier = modifier.dimBehindDialog(showAddUser || switchUserWithPin != null),
            ) {
                // One layout, in every theme. This screen used to keep the classic centred list
                // behind a `LocalLiquidGlass` branch, and because that local is only known once
                // preferences load, a cold start drew the old "Select User" column for a frame or
                // two before the new one replaced it. A login screen that flickers through its
                // previous design is a bug even when the design that lands is right. The left
                // column is the question, the right pane is the answer — profiles as rows, not a
                // horizontal strip the household has to scroll through.
                if (phone) {
                    // On a phone the two blocks cannot sit side by side and overlap each other,
                    // so they stack (portrait) or share the width (landscape).
                    // Clear the status bar: the heading used to sit under the clock on a phone.
                    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
                        val landscape = maxWidth > maxHeight
                        if (landscape) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                SwitchUserHeader(server, Modifier.weight(1f), state.autoSignInStatus)
                                userListContent(Modifier.weight(1f))
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 20.dp),
                            ) {
                                SwitchUserHeader(server, Modifier.fillMaxWidth(), state.autoSignInStatus)
                                userListContent(Modifier.fillMaxWidth().weight(1f, fill = false))
                            }
                        }
                        SwitchErrorMessage(message)
                    }
                } else {
                    SwitchUserHeader(
                        server,
                        Modifier.align(Alignment.CenterStart).padding(start = 72.dp).width(470.dp),
                        state.autoSignInStatus,
                    )
                    userListContent(
                        Modifier
                            .then(
                                if (expressive) {
                                    Modifier.expressiveEnter(fromScale = 0.94f, delayMillis = 60)
                                } else {
                                    Modifier
                                },
                            ).align(Alignment.TopEnd)
                            .padding(top = 84.dp, end = 60.dp),
                    )
                    SwitchErrorMessage(message)
                }
            }
        }
    }

    if (showAddUser) {
        // The quick connect probe is a separate request from the user list, so it can arrive
        // after the dialog opens. The override follows the probe until the viewer picks
        // password login; otherwise a quick connect server opens on the password form.
        var useQuickConnectOverride by remember { mutableStateOf<Boolean?>(null) }
        val useQuickConnect = useQuickConnectOverride ?: state.quickConnectEnabled
        LaunchedEffect(Unit) {
            viewModel.clearSwitchUserState()
            viewModel.resetAttempts()
        }
        LaunchedEffect(useQuickConnect) {
            if (useQuickConnect) {
                viewModel.initiateQuickConnect(server, addUser)
            }
        }
        BasicDialog(
            onDismissRequest = {
                viewModel.cancelQuickConnect()
                hideAddUserDialog()
            },
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                ),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .focusGroup()
                        .padding(16.dp)
                        .fillMaxWidth(if (isPhoneLayout()) 0.94f else .4f)
                        .then(if (isPhoneLayout()) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            ) {
                if (useQuickConnect) {
                    val quickConnectButtonFocus = remember { FocusRequester() }
                    LaunchedEffect(state.quickConnectStatus, state.switchUserState) {
                        // The switch-to-password button is the dialog's only focusable control.
                        quickConnectButtonFocus.tryRequestFocus()
                    }
                    if (state.quickConnectStatus == null && state.switchUserState !is LoadingState.Error) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier =
                                Modifier
                                    .height(32.dp)
                                    .align(Alignment.CenterHorizontally),
                        ) {
                            CircularProgress(Modifier.size(20.dp))
                            Text(
                                text = "Waiting for Quick Connect code...",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocalContentColor.current,
                                textAlign = TextAlign.Center,
                                modifier = Modifier,
                            )
                        }
                    } else if (state.quickConnectStatus != null) {
                        Text(
                            text = "Use Quick Connect on your device to authenticate to ${server.name ?: server.url}",
                            style = MaterialTheme.typography.titleMedium,
                            color = LocalContentColor.current,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = state.quickConnectStatus?.code ?: "Failed to get code",
                            style = MaterialTheme.typography.displayMedium,
                            color = LocalContentColor.current,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    UserStateError(state.switchUserState)
                    TextButton(
                        stringRes = R.string.username_or_password,
                        onClick = {
                            viewModel.cancelQuickConnect()
                            viewModel.clearSwitchUserState()
                            useQuickConnectOverride = false
                        },
                        modifier =
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .focusRequester(quickConnectButtonFocus),
                    )
                } else {
                    var password by remember { mutableStateOf("") }
                    val onSubmit = {
                        viewModel.login(
                            server,
                            addUser,
                            username,
                            password,
                        )
                    }
                    val focusRequester = remember { FocusRequester() }
                    val passwordFocusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        if (username.isBlank()) {
                            focusRequester.tryRequestFocus()
                        } else {
                            passwordFocusRequester.tryRequestFocus()
                        }
                    }
                    // The first line of the dialog is its title, at the sheet's scale. It used
                    // to open with one long sentence of instructions in the body size, which
                    // is what made the login sheet read as a leftover from the old setup flow.
                    Text(
                        text = stringResource(R.string.login),
                        style =
                            if (LocalLiquidGlass.current) {
                                GlassType.sectionTitle
                            } else {
                                MaterialTheme.typography.headlineSmall
                            },
                        color = LocalContentColor.current,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Sign in to ${server.name ?: server.url}",
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    UserStateError(state.switchUserState)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .then(if (isPhoneLayout()) Modifier.fillMaxWidth() else Modifier),
                    ) {
                        Text(
                            text = stringResource(R.string.username),
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        EditTextBox(
                            value = username,
                            onValueChange = { username = it },
                            keyboardOptions =
                                KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next,
                                ),
                            keyboardActions =
                                KeyboardActions(
                                    onNext = {
                                        passwordFocusRequester.tryRequestFocus()
                                    },
                                ),
                            //                                onKeyboardAction = {
//                                    passwordFocusRequester.tryRequestFocus()
//                                },
                            isInputValid = { state.switchUserState !is LoadingState.Error },
                            modifier =
                                Modifier
                                    .focusRequester(focusRequester)
                                    .then(if (isPhoneLayout()) Modifier.weight(1f) else Modifier),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .align(Alignment.CenterHorizontally)
                                .then(if (isPhoneLayout()) Modifier.fillMaxWidth() else Modifier),
                    ) {
                        Text(
                            text = stringResource(R.string.password),
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        LaunchedEffect(password) {
                            viewModel.clearSwitchUserState()
                        }
                        EditTextBox(
                            value = password,
                            onValueChange = { password = it },
                            keyboardOptions =
                                KeyboardOptions(
                                    capitalization = KeyboardCapitalization.None,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Go,
                                ),
                            keyboardActions =
                                KeyboardActions(
                                    onGo = { onSubmit.invoke() },
                                ),
                            isInputValid = { state.switchUserState !is LoadingState.Error },
                            modifier =
                                Modifier
                                    .focusRequester(passwordFocusRequester)
                                    .then(if (isPhoneLayout()) Modifier.weight(1f) else Modifier),
                        )
                    }
                    TextButton(
                        stringRes = R.string.login,
                        onClick = { onSubmit.invoke() },
                        enabled = username.isNotNullOrBlank(),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                if (state.loginAttempts > 2) {
                    Text(
                        text = "Trouble logging in?",
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    TextButton(
                        stringRes = R.string.show_debug_info,
                        onClick = {
                            viewModel.navigationManager.navigateTo(Destination.Debug)
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
    }
    switchUserWithPin?.let { user ->
        PinEntryDialog(
            onDismissRequest = { switchUserWithPin = null },
            onClickServerAuth = {
                showAddUserDialog(user)
                switchUserWithPin = null
            },
            onTextChange = {
                if (it == user.pin) {
                    // Close the PIN sheet before switching: if the token has expired the error
                    // handler opens the login sheet, and both dialogs must not stack.
                    switchUserWithPin = null
                    trySwitchUser(user)
                }
            },
        )
    }
}

@Composable
private fun SwitchUserHeader(
    server: JellyfinServer,
    modifier: Modifier = Modifier,
    autoSignInStatus: String? = null,
) {
    val expressive = LocalMaterialExpressive.current
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier.then(
                if (expressive) {
                    Modifier.expressiveEnter(fromScale = 0.96f)
                } else {
                    Modifier
                },
            ),
    ) {
        Text(
            text = stringResource(R.string.who_is_watching),
            style = if (expressive) MaterialTheme.typography.displaySmall else GlassType.hero,
            color = if (expressive) MaterialTheme.colorScheme.onBackground else Color.White,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(if (expressive) 8.dp else 6.dp)
                        .background(
                            if (expressive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White.copy(alpha = 0.55f)
                            },
                            CircleShape,
                        ),
            )
            Text(
                text = server.name ?: server.url,
                style = if (expressive) MaterialTheme.typography.titleMedium else GlassType.heroSub,
                color =
                    if (expressive) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        Color.White.copy(alpha = 0.66f)
                    },
            )
        }
        Text(
            text = stringResource(R.string.profile_switch_hint),
            style =
                if (expressive) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    GlassType.settingsSummary.copy(lineHeight = 20.sp)
                },
            color =
                if (expressive) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    Color.White.copy(alpha = 0.46f)
                },
            modifier =
                Modifier
                    .padding(top = 8.dp)
                    .then(if (isPhoneLayout()) Modifier.fillMaxWidth() else Modifier.width(390.dp)),
        )
        autoSignInStatus?.let { status ->
            Text(
                text = status,
                style =
                    if (expressive) {
                        MaterialTheme.typography.bodyMedium
                    } else {
                        GlassType.settingsSummary.copy(lineHeight = 20.sp)
                    },
                color =
                    if (expressive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.White.copy(alpha = 0.78f)
                    },
            )
        }
        SwitchUserUpdateSection(Modifier.fillMaxWidth())
    }
}

@Composable
private fun UserStateError(
    userState: LoadingState,
    modifier: Modifier = Modifier,
) {
    when (val s = userState) {
        is LoadingState.Error -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = modifier,
            ) {
                s.message?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (s.exception != null) {
                    s.exception.localizedMessage?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    s.exception.cause?.localizedMessage?.let {
                        Text(
                            text = "Cause: $it",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        else -> {}
    }
}
