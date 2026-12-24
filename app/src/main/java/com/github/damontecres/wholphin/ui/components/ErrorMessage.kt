package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.theme.GlassTokens
import com.github.damontecres.wholphin.ui.theme.GlassType
import com.github.damontecres.wholphin.ui.theme.LocalLiquidGlass
import com.github.damontecres.wholphin.ui.theme.glassSurface
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.LoadingState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ErrorViewModel
    @Inject
    constructor(
        private val serverReportService: ServerReportService,
    ) : ViewModel() {
        fun sendLogs() {
            viewModelScope.launchIO { serverReportService.sendAppLogs() }
        }
    }

/**
 * Displays an error message and/or exception
 */
@Composable
fun ErrorMessage(
    message: String?,
    exception: Throwable?,
    modifier: Modifier = Modifier,
    viewModel: ErrorViewModel = hiltViewModel(),
) {
    val glass = LocalLiquidGlass.current
    val content: @Composable () -> Unit = {
        Text(
            text = stringResource(R.string.compose_error_message_title),
            color = if (glass) Color.White else MaterialTheme.colorScheme.error,
            style = if (glass) GlassType.sectionTitle else MaterialTheme.typography.titleMedium,
        )
        TextButton(
            stringRes = R.string.send_app_logs,
            glassFilled = glass,
            onClick = {
                viewModel.sendLogs()
            },
        )
        val bodyColor = if (glass) Color.White.copy(alpha = 0.86f) else MaterialTheme.colorScheme.error
        message?.let {
            Text(
                text = it,
                color = bodyColor,
                style = if (glass) GlassType.rowTitle else MaterialTheme.typography.titleLarge,
            )
        }
        exception?.localizedMessage?.let {
            Text(
                text = it,
                color = bodyColor,
                style = if (glass) GlassType.meta else MaterialTheme.typography.titleMedium,
            )
        }
        var cause = exception?.cause
        while (cause != null) {
            cause.localizedMessage?.let {
                Text(
                    text = "Caused by: $it",
                    color = bodyColor.copy(alpha = if (glass) 0.7f else 1f),
                    style = if (glass) GlassType.meta else MaterialTheme.typography.titleSmall,
                )
            }
            cause = cause.cause
        }
    }
    if (glass) {
        Box(
            modifier = modifier.padding(GlassTokens.screenInset),
            contentAlignment = Alignment.TopStart,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier =
                    Modifier
                        .glassSurface(
                            shape = GlassTokens.panelShape,
                            tint = GlassTokens.emptyStateTint,
                            elevation = GlassTokens.islandElevation,
                            scrim = 1f,
                        ).padding(24.dp),
            ) {
                content()
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = modifier.padding(16.dp),
        ) {
            content()
        }
    }
}

@Composable
fun ErrorMessage(
    error: LoadingState.Error,
    modifier: Modifier = Modifier,
) = ErrorMessage(
    message = error.message,
    exception = error.exception,
    modifier = modifier,
)

@Composable
fun ErrorMessage(
    error: DataLoadingState.Error,
    modifier: Modifier = Modifier,
) = ErrorMessage(
    message = error.message,
    exception = error.exception,
    modifier = modifier,
)
