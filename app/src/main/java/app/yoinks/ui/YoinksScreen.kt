package app.yoinks.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yoinks.R
import app.yoinks.ThemeMode
import app.yoinks.UiMessage
import app.yoinks.UiState
import app.yoinks.YoinksController
import kotlinx.coroutines.launch
import yoinks.core.DownloadChoice

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YoinksScreen(controller: YoinksController) {
    val context = LocalContext.current
    val state by controller.state.collectAsStateWithLifecycle()
    val history by controller.prefs.history.collectAsStateWithLifecycle()
    val themeMode by controller.prefs.themeMode.collectAsStateWithLifecycle()
    val ytDlpVersion by controller.engine.version.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var input by rememberSaveable { mutableStateOf("") }
    var showThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }

    fun showMessage(text: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    LaunchedEffect(controller) {
        controller.messages.collect { msg ->
            val text = when (msg) {
                UiMessage.NoLinkFound -> context.getString(R.string.msg_no_link)
                UiMessage.Busy -> context.getString(R.string.msg_busy)
                UiMessage.Updating -> context.getString(R.string.msg_updating)
                is UiMessage.Updated -> context.getString(R.string.msg_updated, msg.version)
                is UiMessage.UpToDate -> context.getString(R.string.msg_up_to_date, msg.version)
                UiMessage.UpdateFailed -> context.getString(R.string.msg_update_failed)
            }
            showMessage(text)
        }
    }

    // Android 13+: ask once per launch for notification permission (progress + result).
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Android 9 and older write to the public Download folder directly.
    var pendingChoice by remember { mutableStateOf<DownloadChoice?>(null) }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val choice = pendingChoice
        pendingChoice = null
        if (granted && choice != null) {
            controller.choose(choice)
        } else if (!granted) {
            showMessage(context.getString(R.string.msg_storage_denied))
        }
    }
    val onChoose: (DownloadChoice) -> Unit = { choice ->
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            !hasPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        ) {
            pendingChoice = choice
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            controller.choose(choice)
        }
    }

    BackHandler(enabled = state !is UiState.Idle) { controller.back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    OverflowMenu(
                        ytDlpVersion = ytDlpVersion,
                        onTheme = { showThemeDialog = true },
                        onUpdate = controller::updateYtDlp,
                        onAbout = { showAbout = true },
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.fillMaxSize().padding(padding),
            label = "screen",
        ) { s ->
            when (s) {
                UiState.Idle -> HomeScreen(
                    input = input,
                    onInputChange = { input = it },
                    history = history,
                    onSubmit = controller::submit,
                    onNoLink = { controller.message(UiMessage.NoLinkFound) },
                    onRemoveHistory = controller.prefs::removeHistory,
                )
                is UiState.Analyzing -> AnalyzingScreen(s, onCancel = controller::cancel)
                is UiState.ChoosingFormat -> ChooseFormatScreen(s, onChoose = onChoose)
                is UiState.Downloading -> DownloadingScreen(s, onCancel = controller::cancel)
                is UiState.Done -> DoneScreen(
                    state = s,
                    onOpen = {
                        val intent = Intent(Intent.ACTION_VIEW)
                            .setDataAndType(s.uri, s.mimeType)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            showMessage(context.getString(R.string.msg_no_app))
                        }
                    },
                    onShare = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType(s.mimeType)
                            .putExtra(Intent.EXTRA_STREAM, s.uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, null))
                    },
                    onAnother = {
                        input = ""
                        controller.reset()
                    },
                )
                is UiState.Error -> ErrorScreen(s, onRetry = controller::retry, onBack = controller::reset)
            }
        }
    }

    if (showThemeDialog) {
        ThemeDialog(
            current = themeMode,
            onSelect = {
                controller.prefs.setThemeMode(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false },
        )
    }
    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }
}

private fun hasPermission(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

@Composable
private fun OverflowMenu(
    ytDlpVersion: String?,
    onTheme: () -> Unit,
    onUpdate: () -> Unit,
    onAbout: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }) {
        Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.menu_more))
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_theme)) },
            onClick = {
                expanded = false
                onTheme()
            },
        )
        DropdownMenuItem(
            text = {
                Column {
                    Text(stringResource(R.string.menu_update))
                    Text(
                        text = ytDlpVersion?.let { stringResource(R.string.menu_update_version, it) }
                            ?: stringResource(R.string.menu_update_version_unknown),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            onClick = {
                expanded = false
                onUpdate()
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_about)) },
            onClick = {
                expanded = false
                onAbout()
            },
        )
    }
}

@Composable
private fun ThemeDialog(current: ThemeMode, onSelect: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    val options = listOf(
        ThemeMode.SYSTEM to R.string.theme_system,
        ThemeMode.LIGHT to R.string.theme_light,
        ThemeMode.DARK to R.string.theme_dark,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.menu_theme)) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { (mode, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = mode == current, role = Role.RadioButton) { onSelect(mode) }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == current, onClick = null)
                        Text(stringResource(label), modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null) },
        title = { Text(stringResource(R.string.app_name)) },
        text = {
            Column {
                Text(stringResource(R.string.about_version, version), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.about_text), modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}
