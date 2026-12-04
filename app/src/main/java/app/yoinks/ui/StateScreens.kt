package app.yoinks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yoinks.DownloadService
import app.yoinks.DownloadStage
import app.yoinks.R
import app.yoinks.UiState
import coil3.compose.AsyncImage
import yoinks.core.ChoiceKind
import yoinks.core.DownloadChoice
import yoinks.core.formatBytes
import yoinks.core.formatDuration
import yoinks.core.formatEta
import yoinks.core.formatSpeed

private val ScreenPadding = PaddingValues(16.dp)

@Composable
fun AnalyzingScreen(state: UiState.Analyzing, onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(ScreenPadding)) {
        Card(Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = { Text(platformLabel(state.platform, state.url)) },
                supportingContent = { Text(state.url, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                leadingContent = { PlatformAvatar(state.platform) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator()
                Text(
                    text = stringResource(analyzeStatusText(state.status)),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

@Composable
fun ChooseFormatScreen(state: UiState.ChoosingFormat, onChoose: (DownloadChoice) -> Unit) {
    val videos = state.choices.filter { it.kind == ChoiceKind.VIDEO }
    val audios = state.choices.filter { it.kind == ChoiceKind.AUDIO }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                state.info.thumbnail?.let { thumb ->
                    AsyncImage(
                        model = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = state.info.title ?: state.url,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOfNotNull(
                        platformLabel(state.platform, state.url),
                        state.info.durationSeconds?.takeIf { it > 0 }?.let(::formatDuration),
                        state.info.uploader,
                    ).joinToString(" · ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (videos.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.choose_video)) }
            items(videos, key = { it.id }) { ChoiceItem(it, onChoose) }
        }
        if (audios.isNotEmpty()) {
            item { SectionHeader(stringResource(R.string.choose_audio)) }
            items(audios, key = { it.id }) { ChoiceItem(it, onChoose) }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun ChoiceItem(choice: DownloadChoice, onChoose: (DownloadChoice) -> Unit) {
    ListItem(
        headlineContent = { Text(choiceTitle(choice)) },
        supportingContent = { Text(choiceSubtitle(choice)) },
        leadingContent = {
            Icon(
                painterResource(if (choice.kind == ChoiceKind.AUDIO) R.drawable.ic_music_note else R.drawable.ic_videocam),
                contentDescription = null,
            )
        },
        modifier = Modifier.clickable { onChoose(choice) },
    )
}

@Composable
fun DownloadingScreen(state: UiState.Downloading, onCancel: () -> Unit) {
    val progress = state.progress
    val fraction = progress.fraction
    val determinate = state.stage == DownloadStage.DOWNLOADING && fraction != null

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                state.source.info.thumbnail?.let { thumb ->
                    AsyncImage(
                        model = thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(112.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(16.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.source.info.title ?: state.source.url,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${choiceTitle(state.choice)} · ${state.choice.format}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (determinate) {
            LinearProgressIndicator(progress = { fraction!! }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (state.stage == DownloadStage.DOWNLOADING) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    text = if (fraction != null) {
                        stringResource(R.string.dl_percent, (fraction * 100).toInt())
                    } else {
                        formatBytes(progress.downloadedBytes)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = listOfNotNull(
                        progress.speedBytesPerSecond?.let(::formatSpeed),
                        progress.etaSeconds?.let { stringResource(R.string.dl_eta, formatEta(it)) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (progress.partCount > 1) {
                Text(
                    text = stringResource(R.string.dl_part, progress.part, progress.partCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                text = stringResource(DownloadService.stageText(state.stage)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        OutlinedButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.cancel))
        }
    }
}

@Composable
private fun ResultLayout(
    iconRes: Int,
    iconTint: Color,
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(iconRes), contentDescription = null, tint = iconTint, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
fun DoneScreen(state: UiState.Done, onOpen: () -> Unit, onShare: () -> Unit, onAnother: () -> Unit) {
    ResultLayout(R.drawable.ic_check_circle, MaterialTheme.colorScheme.primary, stringResource(R.string.done_title)) {
        Text(
            text = state.name,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.done_location),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOpen, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done_open)) }
        OutlinedButton(onClick = onShare, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(stringResource(R.string.done_share))
        }
        TextButton(onClick = onAnother, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.done_another))
        }
    }
}

@Composable
fun ErrorScreen(state: UiState.Error, onRetry: () -> Unit, onBack: () -> Unit) {
    ResultLayout(R.drawable.ic_error, MaterialTheme.colorScheme.error, stringResource(R.string.error_title)) {
        Text(
            text = state.message ?: stringResource(R.string.error_generic),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.retry)) }
        TextButton(onClick = onBack, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.back)) }
    }
}
