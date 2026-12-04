package app.yoinks.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yoinks.AnalyzeStatus
import app.yoinks.R
import yoinks.core.ChoiceKind
import yoinks.core.DetectedPlatform
import yoinks.core.DownloadChoice
import yoinks.core.Platform
import yoinks.core.formatBytes

/** A colored letter badge per platform (no third-party logos). */
@Composable
fun PlatformAvatar(platform: DetectedPlatform, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val (background, letter) = when (platform.platform) {
        Platform.YOUTUBE -> Color(0xFFFF0033) to "Y"
        Platform.X -> Color(0xFF14171A) to "X"
        Platform.INSTAGRAM -> Color(0xFFD62976) to "I"
        Platform.THREADS -> Color(0xFF101010) to "@"
        Platform.TIKTOK -> Color(0xFF010101) to "T"
        Platform.VIMEO -> Color(0xFF1AB7EA) to "V"
        Platform.TWITCH -> Color(0xFF9146FF) to "T"
        Platform.REDDIT -> Color(0xFFFF4500) to "R"
        Platform.FACEBOOK -> Color(0xFF1877F2) to "F"
        Platform.OTHER -> MaterialTheme.colorScheme.secondaryContainer to
            (platform.name.firstOrNull()?.uppercase() ?: "•")
    }
    val foreground = if (platform.platform == Platform.OTHER) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        Color.White
    }
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            color = foreground,
            fontWeight = FontWeight.Bold,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}

@Composable
fun platformLabel(platform: DetectedPlatform, url: String): String =
    platform.name.ifEmpty { url }

@Composable
fun choiceTitle(choice: DownloadChoice): String = when {
    choice.kind == ChoiceKind.AUDIO -> stringResource(R.string.choice_audio)
    choice.resolution != null -> choice.resolution!!
    else -> stringResource(R.string.choice_best)
}

@Composable
fun choiceSubtitle(choice: DownloadChoice): String =
    listOfNotNull(
        choice.format,
        choice.estimatedBytes?.let { stringResource(R.string.choice_size, formatBytes(it)) },
    ).joinToString(" · ")

@StringRes
fun analyzeStatusText(status: AnalyzeStatus): Int = when (status) {
    AnalyzeStatus.PREPARING -> R.string.analyzing_preparing
    AnalyzeStatus.UPDATING -> R.string.analyzing_updating
    AnalyzeStatus.FETCHING -> R.string.analyzing_fetching
}
