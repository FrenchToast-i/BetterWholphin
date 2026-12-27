package com.github.damontecres.wholphin.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.OverviewText
import com.github.damontecres.wholphin.ui.components.phoneTouchClick
import com.github.damontecres.wholphin.ui.theme.GlassPanel
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.glassCapsule
import org.jellyfin.sdk.model.api.ImageType

/** The shell already adds 12dp on a phone; this brings a detail page's edges to 16dp. */
internal val PhoneDetailExtraInset = 4.dp

private val PhoneHeaderShape = RoundedCornerShape(16.dp)

@Composable
internal fun PhoneDetailTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = LocalLiquidGlass.current
    val backLabel = stringResource(R.string.back)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .semantics { contentDescription = backLabel }
                    .then(
                        if (glass) {
                            Modifier.glassCapsule(shape = GlassTokens.barShape)
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        },
                    ).phoneTouchClick(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = if (glass) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

/** A 16:9 header image for a phone detail page, with a dark fallback bed behind it. */
@Composable
internal fun PhoneDetailHeroArt(
    item: BaseItem?,
    modifier: Modifier = Modifier,
) {
    val imageService = LocalImageUrlService.current
    val imageUrl =
        remember(item?.id) {
            if (item == null) {
                null
            } else {
                imageService.getItemImageUrl(
                    item = item,
                    imageType = ImageType.BACKDROP,
                    fillWidth = 960,
                    useSeriesForPrimary = true,
                ) ?: imageService.getItemImageUrl(
                    item = item,
                    imageType = ImageType.PRIMARY,
                    fillWidth = 600,
                    useSeriesForPrimary = true,
                )
            }
        }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(PhoneHeaderShape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A2633), Color(0xFF121016)),
                    ),
                ),
    ) {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The phone detail page's opening block: back button, 16:9 art, then one glass pane with the
 * title, short metadata, actions and the synopsis. The television header keeps its own layout;
 * only a phone composes this one.
 */
@Composable
internal fun PhoneDetailHeader(
    item: BaseItem?,
    title: String,
    onBack: () -> Unit,
    meta: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
    overview: String? = null,
    overviewOnClick: () -> Unit = {},
    footer: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val glass = LocalLiquidGlass.current
    Column(
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        // The phone shell's top app bar owns the Back control; the detail header starts at the art.
        PhoneDetailHeroArt(item = item)
        val copy: @Composable () -> Unit = {
            Column(
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                if (!kicker.isNullOrBlank()) {
                    Text(
                        text = kicker.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            letterSpacing = 1.1.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        lineHeight = 29.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                meta()
                extra?.invoke(this)
                actions()
                if (!overview.isNullOrBlank()) {
                    OverviewText(
                        overview = overview,
                        maxLines = 5,
                        onClick = overviewOnClick,
                        textBoxHeight = Dp.Unspecified,
                    )
                }
                footer?.invoke(this)
            }
        }
        if (glass) {
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                scrim = 1f,
            ) {
                copy()
            }
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(PhoneHeaderShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)),
            ) {
                copy()
            }
        }
    }
}
