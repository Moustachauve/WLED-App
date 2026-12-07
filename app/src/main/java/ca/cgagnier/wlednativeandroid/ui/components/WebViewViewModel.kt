package ca.cgagnier.wlednativeandroid.ui.components

import android.content.Context
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ca.cgagnier.wlednativeandroid.WebViewHolder
import ca.cgagnier.wlednativeandroid.model.Device
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class WebViewViewModel(private val webViewHolder: WebViewHolder) : ViewModel() {
    constructor(context: Context) : this(WebViewHolder(context))

    fun webView(): StateFlow<WebView> = webViewHolder.webViewFlow

    val backQueue = ArrayDeque<String>(5)
    var displayedDevice: Device? = null
    var pendingDownload: PendingDownload? by mutableStateOf(null)
    var downloadFolder: DownloadFolder? by mutableStateOf(null)
        private set
    var downloadFeedback: DownloadFeedback? by mutableStateOf(null)
        private set

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var folderJob: Job? = null
    private var dismissFeedbackJob: Job? = null

    var firstLoad: Boolean
        get() {
            return webViewHolder.firstLoad
        }
        set(isFirstLoad) {
            webViewHolder.firstLoad = isFirstLoad
        }

    fun onStartFileUpload(callback: ValueCallback<Array<Uri>>) {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = callback
    }

    fun onReceiveFileUploadResult(uris: Array<Uri>?) {
        filePathCallback?.onReceiveValue(uris)
        filePathCallback = null
    }

    fun updateDownloadFolder(load: suspend () -> DownloadFolder) {
        folderJob?.cancel()
        downloadFolder = null
        folderJob = viewModelScope.launch { downloadFolder = load() }
    }

    fun resetDownloadFolder(clear: suspend () -> Unit) {
        folderJob?.cancel()
        downloadFolder = DownloadFolder()
        folderJob = viewModelScope.launch { clear() }
    }

    fun startDownload(fileName: String, execute: suspend () -> DownloadFeedback) {
        pendingDownload = null
        dismissFeedbackJob?.cancel()
        downloadFeedback = DownloadFeedback.InProgress(fileName)
        viewModelScope.launch {
            downloadFeedback = execute()
            dismissFeedbackJob?.cancel()
            dismissFeedbackJob = viewModelScope.launch {
                delay(SNACKBAR_AUTO_DISMISS_MS)
                downloadFeedback = null
            }
        }
    }

    fun dismissDownloadFeedback() {
        dismissFeedbackJob?.cancel()
        downloadFeedback = null
    }

    override fun onCleared() {
        super.onCleared()
        onReceiveFileUploadResult(null)
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(WebViewViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return WebViewViewModel(context) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
