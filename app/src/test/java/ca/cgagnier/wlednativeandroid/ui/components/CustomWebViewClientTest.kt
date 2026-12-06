package ca.cgagnier.wlednativeandroid.ui.components

import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CustomWebViewClientTest {

    private fun createClientWithLoadingState(): Pair<CustomWebViewClient, WebViewState> {
        val state = WebViewState(WebContent.NavigatorOnly).apply {
            loadingState = LoadingState.Loading(0.2f)
        }
        val client = CustomWebViewClient().apply {
            this.state = state
        }
        return client to state
    }

    @Test
    fun `onReceivedError marks loading finished and sets isError for main frame error`() {
        val (client, state) = createClientWithLoadingState()
        val request = mockk<WebResourceRequest>(relaxed = true) {
            every { isForMainFrame } returns true
        }
        val error = mockk<WebResourceError>(relaxed = true)

        client.onReceivedError(view = null, request = request, error = error)

        assertTrue(state.isError)
        assertEquals(LoadingState.Finished, state.loadingState)
    }

    @Test
    fun `onReceivedError preserves loading state for subframe resource error`() {
        val (client, state) = createClientWithLoadingState()
        val request = mockk<WebResourceRequest>(relaxed = true) {
            every { isForMainFrame } returns false
        }
        val error = mockk<WebResourceError>(relaxed = true)

        client.onReceivedError(view = null, request = request, error = error)

        assertFalse(state.isError)
        assertEquals(LoadingState.Loading(0.2f), state.loadingState)
    }

    @Test
    fun `buildWebViewUserAgent appends wled-native token to default user agent`() {
        val defaultUa =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9; wv) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"

        assertEquals("$defaultUa wled-native/1", buildWebViewUserAgent(defaultUa))
    }

    @Test
    fun `buildWebViewUserAgent does not duplicate token when already present`() {
        val existingUa = "Mozilla/5.0 Mobile Safari/537.36 wled-native/1"

        assertEquals(existingUa, buildWebViewUserAgent(existingUa))
    }

    @Test
    fun `buildWebViewUserAgent returns token when default user agent is null or blank`() {
        assertEquals("wled-native/1", buildWebViewUserAgent(null))
        assertEquals("wled-native/1", buildWebViewUserAgent("   "))
    }
}
