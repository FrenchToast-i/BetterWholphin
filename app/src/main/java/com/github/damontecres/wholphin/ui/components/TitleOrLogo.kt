package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.logCoilError
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

@Composable
fun TitleOrLogo(
    title: String?,
    logoImageUrl: String?,
    showLogo: Boolean,
    modifier: Modifier = Modifier,
    logoHeight: Dp = HeaderUtils.logoHeight,
    titleTextStyle: TextStyle? = null,
) {
    // Keyed on the URL: without this, one logo that failed to load disabled every following
    // item's logo in the same header, because the state survived the item change.
    var imageError by remember(logoImageUrl) { mutableStateOf(false) }
    var imageLoaded by remember(logoImageUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier.heightIn(max = logoHeight),
    ) {
        // The title is drawn underneath while the logo is still in flight. A header that only
        // swaps text for an image draws an empty band on a slow connection — the pane looked
        // like it had lost its title entirely until Coil answered.
        if (showLogo && logoImageUrl != null && !imageError && !imageLoaded) {
            Title(title, Modifier, titleTextStyle)
        }
        if (showLogo && logoImageUrl != null && !imageError) {
            AsyncImage(
                model = logoImageUrl,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                onSuccess = { imageLoaded = true },
                onError = {
                    logCoilError(logoImageUrl, it.result)
                    imageError = true
                },
                modifier =
                    Modifier
                        .height(logoHeight)
                        .widthIn(max = 320.dp),
            )
        } else {
            // No logo, logos switched off, or the image failed: the title is the header.
            Title(title, Modifier, titleTextStyle)
        }
    }
}

@Composable
private fun Title(
    title: String?,
    modifier: Modifier = Modifier,
    style: TextStyle? = null,
) {
    Text(
        text = title ?: "",
        color = MaterialTheme.colorScheme.onSurface,
        style = style ?: MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
fun TitleOrLogo(
    item: BaseItem?,
    showLogo: Boolean,
    modifier: Modifier = Modifier,
) {
    val logoImageUrl = rememberLogoUrl(item)
    TitleOrLogo(
        title = item?.title,
        logoImageUrl = logoImageUrl,
        showLogo = showLogo,
        modifier = modifier,
    )
}

@Composable
fun rememberLogoUrl(item: BaseItem?): String? {
    val imageUrlService = LocalImageUrlService.current
    return remember(item?.id) {
        if ((item?.type == BaseItemKind.EPISODE || item?.type == BaseItemKind.SEASON) &&
            item.data.seriesId != null &&
            item.data.parentLogoImageTag != null
        ) {
            imageUrlService.getItemImageUrl(
                itemId = item.data.seriesId!!,
                imageType = ImageType.LOGO,
                tag = item.data.parentLogoImageTag.takeIf { item.data.parentLogoItemId == item.data.seriesId },
            )
        } else if (ImageType.LOGO in item?.data?.imageTags.orEmpty()) {
            imageUrlService.getItemImageUrl(item, ImageType.LOGO)
        } else {
            null
        }
    }
}

@Composable
fun SimpleTitleOrLogo(
    item: BaseItem?,
    showLogo: Boolean,
    modifier: Modifier = Modifier,
) {
    val logoImageUrl = rememberLogoUrl(item)
    var imageError by remember(logoImageUrl) { mutableStateOf(false) }
    var imageLoaded by remember(logoImageUrl) { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        if (showLogo && logoImageUrl != null && !imageError && !imageLoaded) {
            Title(item?.title, Modifier)
        }
        if (showLogo && logoImageUrl != null && !imageError) {
            AsyncImage(
                model = logoImageUrl,
                contentDescription = item?.title,
                contentScale = ContentScale.Fit,
                onSuccess = { imageLoaded = true },
                onError = {
                    logCoilError(logoImageUrl, it.result)
                    imageError = true
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Title(item?.title, Modifier)
        }
    }
}
