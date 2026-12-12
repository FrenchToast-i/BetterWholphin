package com.github.damontecres.wholphin.ui.router

/**
 * The parts a screen shows, so two sessions can take one page each.
 *
 * This app is one television, one remote and one back stack; there is no room for a second router
 * and no reason for one. What there *is* room for is a place to say which page owns which file,
 * so a change to the search field, the home list and the stream server are three separate jobs
 * that cannot overwrite each other. The table below is that map.
 *
 * The map is documentation with a test (`RouteTableTest`): if a page moves, the table is wrong and
 * the test says so. It knows nothing about playback or focus and must never grow into a router.
 */
object RouteTable {
    /** One screen and the files that make it. Paths are relative to `app/src/main`. */
    data class Route(
        val name: String,
        val files: List<String>,
    )

    val routes: List<Route> =
        listOf(
            Route(
                name = "home",
                files =
                    listOf(
                        "java/com/github/damontecres/wholphin/ui/main/HomePage.kt",
                    ),
            ),
            Route(
                name = "search",
                files =
                    listOf(
                        "java/com/github/damontecres/wholphin/ui/search/SearchFieldRow.kt",
                        "java/com/github/damontecres/wholphin/ui/search/SearchPage.kt",
                    ),
            ),
            Route(
                name = "top_bar",
                files =
                    listOf(
                        "java/com/github/damontecres/wholphin/ui/nav/GlassTopBar.kt",
                        "java/com/github/damontecres/wholphin/ui/nav/FocusPaths.kt",
                    ),
            ),
            Route(
                name = "music",
                files =
                    listOf(
                        "java/com/github/damontecres/wholphin/ui/detail/music/NowPlayingPage.kt",
                        "java/com/github/damontecres/wholphin/ui/detail/music/NowPlayingOverlay.kt",
                        "java/com/github/damontecres/wholphin/ui/detail/music/NowPlayingScaffold.kt",
                        "java/com/github/damontecres/wholphin/ui/detail/music/LyricsContent.kt",
                        "java/com/github/damontecres/wholphin/ui/detail/music/LyricScroller.kt",
                        "java/com/github/damontecres/wholphin/ui/detail/music/WordHighlight.kt",
                    ),
            ),
            Route(
                name = "season",
                files =
                    listOf(
                        "java/com/github/damontecres/wholphin/ui/theme/Snowfall.kt",
                        "java/com/github/damontecres/wholphin/ui/theme/ChristmasLights.kt",
                        "java/com/github/damontecres/wholphin/ui/theme/ChristmasMode.kt",
                    ),
            ),
            Route(
                name = "stream",
                files =
                    listOf(
                        "java/com/github/damontecres/wholphin/services/StreamServerService.kt",
                        "java/com/github/damontecres/wholphin/services/StreamSourcePolicy.kt",
                    ),
            ),
        )

    /** The route that owns [path], or null when no page claims it (a shared or a service file). */
    fun owner(path: String): String? {
        val normalized = path.replace('\\', '/')
        return routes.firstOrNull { route -> route.files.any { normalized.endsWith(it) } }?.name
    }
}
