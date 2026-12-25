package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.GlassToggle
import com.github.damontecres.wholphin.ui.components.DialogParams
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.theme.LocalMaterialExpressive
import com.github.damontecres.wholphin.ui.theme.expressiveEffectsSpec
import com.github.damontecres.wholphin.ui.theme.expressiveSpatialSpec

@Composable
fun <T> MultiChoicePreference(
    title: String,
    summary: String?,
    possibleValues: List<T>,
    selectedValues: Set<T>,
    onValueChange: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    valueDisplay: @Composable (index: Int, item: T) -> Unit = { _, item -> Text(item.toString()) },
    subtitleDisplay: @Composable (index: Int, item: T) -> Unit = { _, item -> },
) {
//    val values = stringArrayResource(preference.displayValues).toList()
//    val summary =
//        preference.summary?.let { stringResource(it) }
//            ?: preference.summary(context, value)
    val localSelectedValues =
        remember {
            val list = mutableStateSetOf<T>()
            list.addAll(selectedValues)
            list
        }
    LaunchedEffect(selectedValues) {
        if (localSelectedValues != selectedValues) {
            localSelectedValues.clear()
            localSelectedValues.addAll(selectedValues)
        }
    }

    val onClick = { item: T ->
        if (localSelectedValues.contains(item)) {
            localSelectedValues.remove(item)
        } else {
            localSelectedValues.add(item)
        }
        onValueChange.invoke(localSelectedValues.toList())
    }

    var dialogParams by remember { mutableStateOf<DialogParams?>(null) }

    ClickPreference(
        title = title,
        summary = summary,
        onClick = {
            dialogParams =
                DialogParams(
                    title = title,
                    fromLongClick = false,
                    items =
                        possibleValues.mapIndexed { index, item ->
                            DialogItem(
                                headlineContent = { valueDisplay.invoke(index, item) },
                                supportingContent = { subtitleDisplay.invoke(index, item) },
                                trailingContent = {
                                    GlassToggle(
                                        checked = localSelectedValues.contains(item),
                                        onCheckedChange = {
                                            onClick.invoke(item)
                                        },
                                    )
                                },
                                onClick = {
                                    onClick.invoke(item)
                                },
                            )
                        },
                )
        },
        interactionSource = interactionSource,
        modifier = modifier,
    )
    val expressive = LocalMaterialExpressive.current
    AnimatedVisibility(
        visible = dialogParams != null,
        enter =
            if (expressive) {
                fadeIn(animationSpec = expressiveEffectsSpec()) +
                    scaleIn(animationSpec = expressiveSpatialSpec(), initialScale = 0.94f)
            } else {
                fadeIn() + expandIn()
            },
        exit =
            if (expressive) {
                fadeOut(animationSpec = expressiveEffectsSpec()) +
                    scaleOut(animationSpec = expressiveSpatialSpec(), targetScale = 0.94f)
            } else {
                shrinkOut() + fadeOut()
            },
    ) {
        dialogParams?.let {
            DialogPopup(
                showDialog = true,
                title = it.title,
                dialogItems = it.items,
                onDismissRequest = { dialogParams = null },
                dismissOnClick = false,
            )
        }
    }
}
