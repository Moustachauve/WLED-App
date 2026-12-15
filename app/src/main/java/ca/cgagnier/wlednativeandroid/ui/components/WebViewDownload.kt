package ca.cgagnier.wlednativeandroid.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.URLUtil
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import ca.cgagnier.wlednativeandroid.R
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.io.encoding.Base64

private const val TAG = "ui.components.WebViewDownload"
internal const val DEFAULT_DOWNLOAD_FOLDER_LABEL = "~/Download"
private const val PRIMARY_STORAGE_PREFIX = "primary:"
private const val DEFAULT_MIME_TYPE = "application/octet-stream"
private const val PERSISTABLE_FOLDER_FLAGS =
    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

private val DEVICE_NAME_SANITIZE_REGEX = Regex("[^a-zA-Z0-9 \\-_]")
private val FILE_STEM_SANITIZE_REGEX = Regex("[/\\\\\\u0000-\\u001F]")
private val BASE64_DECODER = Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL)

data class WebViewDownloadRequest(
    val url: String,
    val contentDisposition: String,
    val mimeType: String,
    val contentLength: Long,
)

class PendingDownload(
    val url: String,
    val mimeType: String,
    val suggestedFileName: String,
    val contentLength: Long = -1L,
    val decodedBytes: ByteArray? = null,
)

data class DownloadFolder(val treeUri: Uri? = null, val displayLabel: String = DEFAULT_DOWNLOAD_FOLDER_LABEL)

sealed interface DownloadFeedback {
    data class InProgress(val fileName: String) : DownloadFeedback
    data class Saved(val uri: Uri, val fileName: String, val folderLabel: String, val mimeType: String) :
        DownloadFeedback
    data class Failed(val reason: String, val folderPermissionRevoked: Boolean = false) : DownloadFeedback
}

internal sealed interface DataUriDecodeResult {
    class Success(val bytes: ByteArray) : DataUriDecodeResult
    data object InvalidFormat : DataUriDecodeResult
    data object NonBase64 : DataUriDecodeResult
}

internal fun splitFileName(fileName: String): Pair<String, String> {
    val dotIndex = fileName.lastIndexOf('.')
    return if (dotIndex > 0 && dotIndex < fileName.lastIndex) {
        fileName.substring(0, dotIndex) to fileName.substring(dotIndex)
    } else {
        fileName to ""
    }
}

internal fun sanitizeFileNameStem(stem: String): String = stem
    .trim { it == '.' || it.isWhitespace() }
    .replace(FILE_STEM_SANITIZE_REGEX, "_")

internal fun formatTreeDocumentId(documentId: String): String? {
    if (!documentId.startsWith(PRIMARY_STORAGE_PREFIX)) return null
    val relativePath = documentId.removePrefix(PRIMARY_STORAGE_PREFIX).trim('/')
    return if (relativePath.isEmpty()) "~/" else "~/$relativePath"
}

internal fun createWledFilename(
    deviceName: String,
    guessedFileName: String?,
    mimeType: String,
    dateString: String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()),
): String {
    val sanitizedDeviceName = deviceName.replace(DEVICE_NAME_SANITIZE_REGEX, "_")
    val baseName = guessedFileName?.takeIf { it.isNotBlank() }
        ?: if (mimeType.contains("json", ignoreCase = true)) "wled_backup.json" else "wled_backup.txt"
    return "${sanitizedDeviceName}_${dateString}_$baseName"
}

internal fun decodeBase64DataUri(url: String): DataUriDecodeResult {
    val commaIndex = url.indexOf(',')
    if (commaIndex == -1) return DataUriDecodeResult.InvalidFormat
    val metadata = url.take(commaIndex)
    if (!metadata.contains(";base64", ignoreCase = true)) return DataUriDecodeResult.NonBase64
    return try {
        val payload = url.substring(commaIndex + 1).filterNot(Char::isWhitespace)
        DataUriDecodeResult.Success(BASE64_DECODER.decode(payload))
    } catch (_: IllegalArgumentException) {
        DataUriDecodeResult.InvalidFormat
    }
}

internal suspend fun fetchDownloadBytes(httpClient: HttpClient, url: String): ByteArray {
    val response = httpClient.get(url) {
        header(HttpHeaders.CacheControl, "no-cache")
        header(HttpHeaders.Accept, ContentType.Any.toString())
    }
    if (!response.status.isSuccess()) {
        throw IOException("HTTP ${response.status.value} ${response.status.description}".trim())
    }
    return response.readRawBytes()
}

fun preparePendingDownload(context: Context, deviceName: String, request: WebViewDownloadRequest): PendingDownload? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        showShortToast(context, context.getString(R.string.download_not_supported_old_android))
        return null
    }
    return when (val scheme = request.url.toUri().scheme?.lowercase(Locale.US)) {
        "http", "https" -> PendingDownload(
            url = request.url,
            mimeType = request.mimeType,
            suggestedFileName = createWledFilename(
                deviceName = deviceName,
                guessedFileName = URLUtil.guessFileName(
                    request.url,
                    request.contentDisposition,
                    request.mimeType,
                ),
                mimeType = request.mimeType,
            ),
            contentLength = request.contentLength,
        )

        "data" -> when (val decoded = decodeBase64DataUri(request.url)) {
            is DataUriDecodeResult.Success -> PendingDownload(
                url = request.url,
                mimeType = request.mimeType,
                suggestedFileName = createWledFilename(deviceName, null, request.mimeType),
                contentLength = decoded.bytes.size.toLong(),
                decodedBytes = decoded.bytes,
            )

            DataUriDecodeResult.InvalidFormat -> {
                showShortToast(context, context.getString(R.string.invalid_data_uri))
                null
            }

            DataUriDecodeResult.NonBase64 -> {
                showShortToast(context, context.getString(R.string.non_base64_not_supported))
                null
            }
        }

        else -> {
            Log.w(TAG, "Unsupported download scheme: $scheme")
            showShortToast(context, context.getString(R.string.download_scheme_not_supported, scheme.orEmpty()))
            null
        }
    }
}

fun loadDownloadFolder(context: Context): DownloadFolder {
    val treeUri = context.contentResolver.persistedUriPermissions
        .firstOrNull { it.isWritePermission }
        ?.uri
        ?: return DownloadFolder()
    return DownloadFolder(treeUri = treeUri, displayLabel = resolveFolderLabel(context, treeUri))
}

fun persistDownloadFolder(context: Context, newTreeUri: Uri): DownloadFolder {
    try {
        context.contentResolver.takePersistableUriPermission(newTreeUri, PERSISTABLE_FOLDER_FLAGS)
    } catch (e: SecurityException) {
        Log.w(TAG, "Unable to persist folder permission for $newTreeUri", e)
    }
    clearPersistedDownloadFolders(context, except = newTreeUri)
    return DownloadFolder(treeUri = newTreeUri, displayLabel = resolveFolderLabel(context, newTreeUri))
}

fun clearPersistedDownloadFolders(context: Context, except: Uri? = null) {
    val resolver = context.contentResolver
    resolver.persistedUriPermissions
        .filter { it.uri != except }
        .forEach { permission ->
            try {
                resolver.releasePersistableUriPermission(permission.uri, PERSISTABLE_FOLDER_FLAGS)
            } catch (e: SecurityException) {
                Log.w(TAG, "Unable to release folder permission for ${permission.uri}", e)
            }
        }
}

@RequiresApi(Build.VERSION_CODES.Q)
suspend fun downloadAndSaveFile(
    context: Context,
    httpClient: HttpClient,
    request: PendingDownload,
    fileName: String,
    folder: DownloadFolder,
): DownloadFeedback = try {
    val bytes = request.decodedBytes ?: fetchDownloadBytes(httpClient, request.url)
    val effectiveMime = request.mimeType.ifBlank { DEFAULT_MIME_TYPE }
    val savedUri = writeBytesToDestination(context, folder, fileName, effectiveMime, bytes)
    val savedName = queryDisplayName(context, savedUri) ?: fileName
    DownloadFeedback.Saved(savedUri, savedName, folder.displayLabel, effectiveMime)
} catch (e: CancellationException) {
    throw e
} catch (e: SecurityException) {
    val folderRevoked = folder.treeUri != null
    if (folderRevoked) {
        clearPersistedDownloadFolders(context)
    }
    Log.e(TAG, "Download permission error", e)
    DownloadFeedback.Failed(
        reason = e.message ?: context.getString(R.string.error_saving_file),
        folderPermissionRevoked = folderRevoked,
    )
} catch (
    // Network and ContentResolver I/O boundary
    @Suppress("TooGenericExceptionCaught")
    e: Exception,
) {
    Log.e(TAG, "Download failed", e)
    DownloadFeedback.Failed(e.message ?: context.getString(R.string.error_saving_file))
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun createDestinationUri(context: Context, folder: DownloadFolder, fileName: String, mimeType: String): Uri {
    val resolver = context.contentResolver
    val destinationUri = if (folder.treeUri == null) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
    } else {
        DocumentsContract.createDocument(resolver, treeDocumentUri(folder.treeUri), mimeType, fileName)
    }
    return destinationUri ?: throw IOException(context.getString(R.string.file_creation_failed))
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun writeBytesToDestination(
    context: Context,
    folder: DownloadFolder,
    fileName: String,
    mimeType: String,
    bytes: ByteArray,
): Uri {
    val resolver = context.contentResolver
    val destinationUri = createDestinationUri(context, folder, fileName, mimeType)

    try {
        val output = resolver.openOutputStream(destinationUri)
            ?: throw IOException(context.getString(R.string.error_saving_file))
        output.use { it.write(bytes) }
        return destinationUri
    } catch (
        // Clean up partial file before rethrowing any write failure
        @Suppress("TooGenericExceptionCaught")
        e: Exception,
    ) {
        runCatching {
            if (folder.treeUri == null) {
                resolver.delete(destinationUri, null, null)
            } else {
                DocumentsContract.deleteDocument(resolver, destinationUri)
            }
        }
        throw e
    }
}

fun shareDownloadedFile(context: Context, uri: Uri, mimeType: String) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType.ifBlank { DEFAULT_MIME_TYPE }
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, null).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(chooser)
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Unable to launch share chooser", e)
        showShortToast(context, context.getString(R.string.download_unable_to_share))
    }
}

internal fun treeDocumentUri(treeUri: Uri): Uri =
    DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))

private fun resolveFolderLabel(context: Context, treeUri: Uri): String {
    val docId = DocumentsContract.getTreeDocumentId(treeUri)
    formatTreeDocumentId(docId)?.let { return it }
    val queriedName = queryDisplayName(context, treeDocumentUri(treeUri))
    return queriedName
        ?: docId.substringAfter(':').ifBlank { docId.trimEnd(':') }.ifBlank { DEFAULT_DOWNLOAD_FOLDER_LABEL }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        val columnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (columnIndex >= 0 && cursor.moveToFirst()) {
            cursor.getString(columnIndex)?.takeIf { it.isNotBlank() }
        } else {
            null
        }
    }
} catch (
    // ContentResolver IPC boundary; unmounted SAF providers can throw runtime exceptions
    @Suppress("TooGenericExceptionCaught")
    e: Exception,
) {
    Log.w(TAG, "Unable to query display name for $uri", e)
    null
}

private fun showShortToast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
