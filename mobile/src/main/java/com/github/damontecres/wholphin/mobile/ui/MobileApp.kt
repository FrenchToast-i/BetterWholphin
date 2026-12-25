package com.github.damontecres.wholphin.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.mobile.MobileContainer
import com.github.damontecres.wholphin.mobile.MobileState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.BaseItemDto
import java.util.UUID

sealed interface MobileScreen {
    data object Home : MobileScreen

    data object Search : MobileScreen

    data object Library : MobileScreen

    data class LibraryItems(val library: BaseItemDto) : MobileScreen

    data class Detail(val itemId: String) : MobileScreen

    data class Player(
        val itemId: String,
        val positionMs: Long,
        val title: String,
        val backdropUrl: String?,
    ) : MobileScreen

    data object Remote : MobileScreen
}

@Composable
fun SignedInContent(
    container: MobileContainer,
    state: MobileState,
) {
    val scope = rememberCoroutineScope()
    val stack = remember { mutableStateListOf<MobileScreen>(MobileScreen.Home) }
    var backdrop by remember { mutableStateOf<String?>(null) }
    val current = stack.lastOrNull() ?: MobileScreen.Home

    val openPlayer: (BaseItemDto, Long, String?) -> Unit = { item, position, url ->
        stack.add(
            MobileScreen.Player(
                itemId = item.id.toString(),
                positionMs = position,
                title = container.itemTitle(item),
                backdropUrl = url,
            ),
        )
    }

    if (current is MobileScreen.Player) {
        PlayerScreen(
            container = container,
            itemId = current.itemId,
            startPositionMs = current.positionMs,
            title = current.title,
            onExit = {
                if (stack.size > 1) stack.removeAt(stack.lastIndex)
            },
            onPlayOnTv = { position ->
                scope.launch {
                    val id = runCatching { UUID.fromString(current.itemId) }.getOrNull()
                    if (id != null && container.playOnTv(id, position)) {
                        if (stack.lastOrNull() is MobileScreen.Player) {
                            stack.removeAt(stack.lastIndex)
                        }
                        stack.add(MobileScreen.Remote)
                    }
                }
            },
        )
        return
    }

    BackHandler(enabled = stack.size > 1) {
        stack.removeAt(stack.lastIndex)
    }

    GlassBackground(backdropUrl = backdrop) {
        Box(Modifier.fillMaxSize()) {
            val isRootTab =
                current is MobileScreen.Home ||
                    current is MobileScreen.Search ||
                    current is MobileScreen.Library
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = if (isRootTab) 92.dp else 0.dp),
            ) {
                when (current) {
                    MobileScreen.Home ->
                        HomeScreen(
                            container = container,
                            state = state,
                            onOpenItem = { item ->
                                backdrop = container.imageUrl(item, org.jellyfin.sdk.model.api.ImageType.BACKDROP, 1280)
                                stack.add(MobileScreen.Detail(item.id.toString()))
                            },
                            onPlayItem = { item, position ->
                                if (state.mode == com.github.damontecres.wholphin.mobile.core.PlayerMode.TV &&
                                    state.selectedTv != null
                                ) {
                                    scope.launch {
                                        if (container.playOnTv(item.id, position)) {
                                            stack.add(MobileScreen.Remote)
                                        }
                                    }
                                } else {
                                    openPlayer(
                                        item,
                                        position,
                                        container.imageUrl(item, org.jellyfin.sdk.model.api.ImageType.BACKDROP, 1280),
                                    )
                                }
                            },
                            onBackdrop = { backdrop = it },
                        )

                    MobileScreen.Search ->
                        SearchScreen(
                            container = container,
                            onOpenItem = { item ->
                                backdrop = container.imageUrl(item, org.jellyfin.sdk.model.api.ImageType.BACKDROP, 1280)
                                stack.add(MobileScreen.Detail(item.id.toString()))
                            },
                        )

                    MobileScreen.Library ->
                        LibraryListScreen(
                            container = container,
                            onOpenLibrary = { library ->
                                backdrop = container.imageUrl(library, org.jellyfin.sdk.model.api.ImageType.BACKDROP, 1280)
                                stack.add(MobileScreen.LibraryItems(library))
                            },
                        )

                    is MobileScreen.LibraryItems ->
                        LibraryItemsScreen(
                            container = container,
                            library = current.library,
                            onOpenItem = { item ->
                                backdrop = container.imageUrl(item, org.jellyfin.sdk.model.api.ImageType.BACKDROP, 1280)
                                stack.add(MobileScreen.Detail(item.id.toString()))
                            },
                            onBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
                        )

                    is MobileScreen.Detail ->
                        DetailScreen(
                            container = container,
                            state = state,
                            itemId = current.itemId,
                            onBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
                            onPlayPhone = { item, position, url -> openPlayer(item, position, url) },
                            onOpenRemote = {
                                if (stack.lastOrNull() !is MobileScreen.Remote) {
                                    stack.add(MobileScreen.Remote)
                                }
                            },
                            onBackdrop = { backdrop = it },
                            onModeChange = container::setMode,
                            onSelectTv = container::selectTv,
                        )

                    MobileScreen.Remote ->
                        RemoteScreen(
                            container = container,
                            state = state,
                            onBack = { if (stack.size > 1) stack.removeAt(stack.lastIndex) },
                        )

                    is MobileScreen.Player -> Unit
                }
            }

            if (isRootTab) {
                BottomBar(
                    current = current,
                    state = state,
                    onTab = { tab ->
                        stack.clear()
                        stack.add(tab)
                        if (tab is MobileScreen.Search) backdrop = null
                    },
                    onRemote = {
                        if (stack.lastOrNull() !is MobileScreen.Remote) {
                            stack.add(MobileScreen.Remote)
                        }
                    },
                )
            }

            val message = state.message
            if (!message.isNullOrBlank()) {
                LaunchedEffect(message) {
                    delay(2_800L)
                    container.clearMessage()
                }
                Box(
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .glassSurface(shape = MobileGlassTokens.pillShape, scrim = 1f, elevation = 12.dp)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomBar(
    current: MobileScreen,
    state: MobileState,
    onTab: (MobileScreen) -> Unit,
    onRemote: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Row(
            modifier =
                Modifier
                    .padding(bottom = 18.dp)
                    .glassSurface(shape = MobileGlassTokens.barShape, elevation = 16.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassPillButton(
                text = "Home",
                onClick = { onTab(MobileScreen.Home) },
                prominent = current is MobileScreen.Home,
            )
            GlassPillButton(
                text = "Search",
                onClick = { onTab(MobileScreen.Search) },
                prominent = current is MobileScreen.Search,
            )
            GlassPillButton(
                text = "Library",
                onClick = { onTab(MobileScreen.Library) },
                prominent = current is MobileScreen.Library,
            )
            if (state.hasTv) {
                GlassPillButton(
                    text = if (state.selectedTv?.hasNowPlaying == true) "TV Remote" else "TV",
                    onClick = onRemote,
                    prominent = state.mode == com.github.damontecres.wholphin.mobile.core.PlayerMode.TV,
                )
            }
        }
    }
}
