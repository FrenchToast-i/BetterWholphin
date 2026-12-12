package com.github.damontecres.wholphin.ui.router

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The map two sessions work from, checked against the tree.
 *
 * A page is a known place or it is not; a file in the table that does not exist sends a session to
 * a path it will not find, and two routes claiming one file is two sessions editing it at once.
 * This test fails on either.
 */
class RouteTableTest {
    private val mainRoot: File? =
        listOf(
            File("src/main"),
            File("app/src/main"),
        ).firstOrNull { it.isDirectory }

    @Test
    fun `every file in the table exists`() {
        val root = mainRoot ?: return
        val missing =
            RouteTable.routes.flatMap { route ->
                route.files.filterNot { File(root, it).isFile }.map { "${route.name}: $it" }
            }
        assertTrue("Missing files: $missing", missing.isEmpty())
    }

    @Test
    fun `no file belongs to two routes`() {
        val owners = mutableMapOf<String, String>()
        val clashes =
            RouteTable.routes.flatMap { route ->
                route.files.mapNotNull { file ->
                    val previous = owners.put(file, route.name)
                    if (previous != null) "$file is in $previous and ${route.name}" else null
                }
            }
        assertTrue("Clashes: $clashes", clashes.isEmpty())
    }

    @Test
    fun `a path is resolved to its route`() {
        assertEquals("music", RouteTable.owner("app/src/main/java/com/github/damontecres/wholphin/ui/detail/music/NowPlayingPage.kt"))
        assertEquals("music", RouteTable.owner("C:\\repo\\app\\src\\main\\java\\com\\github\\damontecres\\wholphin\\ui\\detail\\music\\LyricsContent.kt"))
        assertEquals("search", RouteTable.owner("java/com/github/damontecres/wholphin/ui/search/SearchFieldRow.kt"))
        assertNull(RouteTable.owner("java/com/github/damontecres/wholphin/ui/theme/Glass.kt"))
    }
}
