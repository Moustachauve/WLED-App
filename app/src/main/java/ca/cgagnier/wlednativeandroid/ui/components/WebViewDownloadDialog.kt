package ca.cgagnier.wlednativeandroid.ui.components

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ca.cgagnier.wlednativeandroid.R
import ca.cgagnier.wlednativeandroid.di.IO_DISPATCHER
import ca.cgagnier.wlednativeandroid.ui.theme.WLEDNativeTheme
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private const val TAG = "ui.components.WebViewDownloadDialog"
internal const val SNACKBAR_AUTO_DISMISS_MS = 8_000L

@Composable
fun WebViewDownloadOverlay(webViewViewModel: WebViewViewModel, snackbarModifier: Modifier = Modifier) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val httpClient: HttpClient = koinInject()
    val ioDispatcher: CoroutineDispatcher = koinInject(qualifier = IO_DISPATCHER)
    val pendingDownload = webViewViewModel.pendingDownload
    val folder = webViewViewModel.downloadFolder

    // Registered before folderPicker so any pending ActivityResult after recreation cancels and replaces this load.
    DisposableEffect(pendingDownload) {
        if (pendingDownload != null) {
            webViewViewModel.updateDownloadFolder { withContext(ioDispatcher) { loadDownloadFolder(appContext) } }
        }
        onDispose {}
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            webViewViewModel.updateDownloadFolder {
                withContext(ioDispatcher) { persistDownloadFolder(appContext, uri) }
            }
        }
    }

    if (pendingDownload != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        WebViewDownloadDialog(
            pendingDownload = pendingDownload,
            onDismiss = { webViewViewModel.pendingDownload = null },
            onConfirm = { fileName ->
                val targetFolder = folder ?: return@WebViewDownloadDialog
                webViewViewModel.startDownload(fileName) {
                    withContext(ioDispatcher) {
                        downloadAndSaveFile(appContext, httpClient, pendingDownload, fileName, targetFolder)
                    }
                }
            },
            folderReady = folder != null,
            folderRow = {
                DownloadFolderRow(
                    folder = folder ?: DownloadFolder(),
                    onPickFolder = { launchFolderPicker(folderPicker, folder?.treeUri) },
                    onResetFolder = {
                        webViewViewModel.resetDownloadFolder {
                            withContext(ioDispatcher) { clearPersistedDownloadFolders(appContext) }
                        }
                    },
                )
            },
        )
    }

    webViewViewModel.downloadFeedback?.let { currentFeedback ->
        DownloadFeedbackSnackbar(
            feedback = currentFeedback,
            onShare = { saved ->
                shareDownloadedFile(context, saved.uri, saved.mimeType)
                webViewViewModel.dismissDownloadFeedback()
            },
            onDismiss = webViewViewModel::dismissDownloadFeedback,
            modifier = snackbarModifier,
        )
    }
}

private fun launchFolderPicker(launcher: ActivityResultLauncher<Uri?>, currentTreeUri: Uri?) {
    try {
        launcher.launch(currentTreeUri?.let(::treeDocumentUri))
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Unable to launch folder picker", e)
    }
}

@Composable
fun WebViewDownloadDialog(
    pendingDownload: PendingDownload,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    folderReady: Boolean = true,
    folderRow: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val (initialStem, extension) = remember(pendingDownload.suggestedFileName) {
        splitFileName(pendingDownload.suggestedFileName)
    }
    var nameField by rememberSaveable(pendingDownload, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initialStem, TextRange(0, initialStem.length)))
    }
    val sanitizedStem = sanitizeFileNameStem(nameField.text)
    val canConfirm = folderReady && sanitizedStem.isNotEmpty()
    val formattedSize = remember(pendingDownload.contentLength) {
        pendingDownload.contentLength.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
    }

    AlertDialog(
        properties = blurredDialogProperties(),
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.baseline_download_24), contentDescription = null) },
        title = { DownloadDialogTitle(formattedSize = formattedSize) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = nameField,
                    onValueChange = { nameField = it },
                    label = { Text(stringResource(R.string.download_file_name_label)) },
                    suffix = extension.takeIf { it.isNotEmpty() }?.let { ext -> { Text(ext) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (canConfirm) onConfirm(sanitizedStem + extension) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                folderRow()
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        confirmButton = {
            Button(onClick = { onConfirm(sanitizedStem + extension) }, enabled = canConfirm) {
                Text(stringResource(R.string.download_action))
            }
        },
    )
}

@Composable
private fun DownloadDialogTitle(formattedSize: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.download_file_title),
            textAlign = TextAlign.Center,
        )
        if (formattedSize != null) {
            Text(
                text = "($formattedSize)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DownloadFolderRow(folder: DownloadFolder, onPickFolder: () -> Unit, onResetFolder: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onPickFolder)
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 4.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.outline_folder_24),
            contentDescription = stringResource(R.string.download_choose_folder),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = folder.displayLabel,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (folder.treeUri != null) {
            IconButton(onClick = onResetFolder) {
                Icon(
                    painter = painterResource(R.drawable.baseline_close_24),
                    contentDescription = stringResource(R.string.download_reset_folder),
                )
            }
        }
    }
}

@Composable
private fun DownloadFeedbackSnackbar(
    feedback: DownloadFeedback,
    onShare: (DownloadFeedback.Saved) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Snackbar(
        modifier = modifier,
        action = (feedback as? DownloadFeedback.Saved)?.let { saved ->
            {
                TextButton(
                    onClick = { onShare(saved) },
                    colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor),
                ) {
                    Text(stringResource(R.string.share))
                }
            }
        },
        dismissAction = if (feedback is DownloadFeedback.InProgress) {
            null
        } else {
            {
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.baseline_close_24),
                        contentDescription = stringResource(R.string.dismiss),
                    )
                }
            }
        },
    ) {
        val message = when (feedback) {
            is DownloadFeedback.InProgress -> stringResource(R.string.downloading_file, feedback.fileName)

            is DownloadFeedback.Saved -> stringResource(
                R.string.download_saved_to,
                feedback.fileName,
                feedback.folderLabel,
            )

            is DownloadFeedback.Failed -> stringResource(R.string.download_failed, feedback.reason)
        }
        Text(text = message)
    }
}

@Preview(showBackground = true)
@Composable
private fun WebViewDownloadDialogPreview() {
    WLEDNativeTheme(darkTheme = isSystemInDarkTheme()) {
        WebViewDownloadDialog(
            pendingDownload = PendingDownload(
                url = "http://192.168.1.50/cfg.json",
                mimeType = "application/json",
                suggestedFileName = "wled_cfg_mini sapin de noël.json",
                contentLength = 2345L,
            ),
            onDismiss = {},
            onConfirm = {},
            folderRow = {
                DownloadFolderRow(
                    folder = DownloadFolder(),
                    onPickFolder = {},
                    onResetFolder = {},
                )
            },
        )
    }
}
