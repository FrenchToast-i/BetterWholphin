package com.github.damontecres.wholphin.ui.kids

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.damontecres.wholphin.ui.nav.Destination

/**
 * The two kids pages, drawn from one route.
 *
 * A show's page is pushed as [Destination.PbsShowPage], but the app's restored state remembers the
 * screen as [Destination.Kids], so the route alone cannot say which page a returning viewer meant.
 * The shelf is the default; a show's page is drawn only when its own view model has a show, which
 * happens once the show page has been opened.
 */
@Composable
fun KidsPages(
    destination: Destination,
    modifier: Modifier = Modifier,
) {
    val show: PbsShowViewModel = hiltViewModel()
    val state by show.state.collectAsStateWithLifecycle()
    // A show page always asks for its show, even when the route was restored as the shelf, so the
    // right page comes back after a restart instead of the shelf.
    LaunchedEffect(destination) {
        (destination as? Destination.PbsShowPage)?.let { show.load(it.slug, it.title) }
    }
    if (state.showSlug == null) {
        KidsPage(modifier = modifier)
        return
    }
    PbsShowPage(
        destination =
            Destination.PbsShowPage(
                slug = state.showSlug.orEmpty(),
                title = state.showTitle.orEmpty(),
            ),
        modifier = modifier,
        viewModel = show,
    )
}
