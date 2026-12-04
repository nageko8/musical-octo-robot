package app.yoinks.ui

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.yoinks.R
import yoinks.core.detectPlatform
import yoinks.core.extractUrl

@Composable
fun HomeScreen(
    input: String,
    onInputChange: (String) -> Unit,
    history: List<String>,
    onSubmit: (String) -> Unit,
    onNoLink: () -> Unit,
    onRemoveHistory: (String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }
    var clipboardHasText by remember { mutableStateOf(false) }

    // hasPrimaryClip()/description don't read the content, so no privacy toast is shown.
    LifecycleResumeEffect(clipboard) {
        clipboardHasText = clipboard.hasTextClip()
        onPauseOrDispose { }
    }
    DisposableEffect(clipboard) {
        val listener = ClipboardManager.OnPrimaryClipChangedListener { clipboardHasText = clipboard.hasTextClip() }
        clipboard?.addPrimaryClipChangedListener(listener)
        onDispose { clipboard?.removePrimaryClipChangedListener(listener) }
    }

    fun submit() {
        val url = extractUrl(input)
        if (url == null) onNoLink() else onSubmit(url)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text(stringResource(R.string.home_hint)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_link), contentDescription = null) },
                trailingIcon = {
                    if (input.isNotEmpty()) {
                        IconButton(onClick = { onInputChange("") }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.home_clear))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { submit() }),
            )
        }
        item {
            Button(
                onClick = { submit() },
                enabled = input.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                Text(stringResource(R.string.home_download), modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (clipboardHasText) {
            item {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    AssistChip(
                        onClick = {
                            val text = clipboard?.readText(context) ?: return@AssistChip
                            onInputChange(text)
                            extractUrl(text)?.let(onSubmit)
                        },
                        label = { Text(stringResource(R.string.home_paste)) },
                        leadingIcon = {
                            Icon(painterResource(R.drawable.ic_content_paste), contentDescription = null)
                        },
                    )
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.home_share_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (history.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.home_recent),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
                )
            }
            items(history, key = { it }) { url ->
                RecentItem(
                    url = url,
                    onClick = { onSubmit(url) },
                    onRemove = { onRemoveHistory(url) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun RecentItem(url: String, onClick: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val dismissState = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) onRemove()
    }
    val platform = remember(url) { detectPlatform(url) }
    val deleteLabel = stringResource(R.string.home_recent_delete)
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            val alignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Alignment.CenterEnd
            } else {
                Alignment.CenterStart
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = alignment,
            ) {
                Icon(
                    painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        },
    ) {
        ListItem(
            headlineContent = { Text(platformLabel(platform, url), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Text(
                    text = url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingContent = { PlatformAvatar(platform) },
            modifier = Modifier
                .clickable(onClick = onClick)
                .semantics {
                    customActions = listOf(CustomAccessibilityAction(deleteLabel) { onRemove(); true })
                },
        )
    }
}

private fun ClipboardManager?.hasTextClip(): Boolean {
    if (this == null || !hasPrimaryClip()) return false
    val description = primaryClipDescription ?: return false
    return description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
        description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML) ||
        description.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST)
}

private fun ClipboardManager.readText(context: Context): String? =
    primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        ?.takeIf { it.isNotEmpty() }

