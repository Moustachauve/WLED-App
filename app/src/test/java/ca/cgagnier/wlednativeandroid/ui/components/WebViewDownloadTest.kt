package ca.cgagnier.wlednativeandroid.ui.components

import ca.cgagnier.wlednativeandroid.service.api.installDeviceHttpClientDefaults
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test
import java.io.IOException

class WebViewDownloadTest {

    @Test
    fun `splitFileName separates stem and last extension`() {
        listOf(
            "cfg.json" to ("cfg" to ".json"),
            "wled.backup.json" to ("wled.backup" to ".json"),
            "README" to ("README" to ""),
            ".hidden" to (".hidden" to ""),
            "trailing." to ("trailing." to ""),
        ).forEach { (input, expected) ->
            assertEquals(expected, splitFileName(input), "input=$input")
        }
    }

    @Test
    fun `sanitizeFileNameStem replaces path separators and trims outer dots and whitespace`() {
        assertEquals("a_b_c", sanitizeFileNameStem("  a/b\\c  "))
        assertEquals("v0.16", sanitizeFileNameStem(".v0.16."))
        assertEquals("backup", sanitizeFileNameStem("backup ."))
        assertEquals("", sanitizeFileNameStem("..."))
        assertEquals("", sanitizeFileNameStem(".   ."))
    }

    @Test
    fun `formatTreeDocumentId formats primary storage paths and ignores other roots`() {
        assertEquals("~/Documents/WLED", formatTreeDocumentId("primary:Documents/WLED"))
        assertEquals("~/", formatTreeDocumentId("primary:"))
        assertNull(formatTreeDocumentId("1234-5678:Backups"))
    }

    @Test
    fun `createWledFilename sanitizes device name and falls back for data URIs`() {
        assertEquals(
            "Mini_Sapin_20261206_cfg.json",
            createWledFilename("Mini/Sapin", "cfg.json", "application/json", "20261206"),
        )
        assertEquals(
            "Living Room_20261206_wled_backup.json",
            createWledFilename("Living Room", null, "application/json", "20261206"),
        )
        assertEquals(
            "Living Room_20261206_wled_backup.txt",
            createWledFilename("Living Room", null, "text/plain", "20261206"),
        )
    }

    @Test
    fun `decodeBase64DataUri decodes valid payload including unpadded base64`() {
        val result = decodeBase64DataUri("data:application/json;base64,eyJvbiI6dHJ1ZX0")
        assertTrue(result is DataUriDecodeResult.Success)
        assertArrayEquals("""{"on":true}""".toByteArray(), (result as DataUriDecodeResult.Success).bytes)
    }

    @Test
    fun `decodeBase64DataUri rejects missing comma, invalid base64, and non-base64 metadata`() {
        assertEquals(DataUriDecodeResult.InvalidFormat, decodeBase64DataUri("data:application/json"))
        assertEquals(DataUriDecodeResult.InvalidFormat, decodeBase64DataUri("data:application/json;base64,!!!"))
        assertEquals(DataUriDecodeResult.NonBase64, decodeBase64DataUri("data:text/plain,hello"))
    }

    @Test
    fun `fetchDownloadBytes downloads payload with no-cache and wildcard Accept headers`() = runTest {
        var cacheControl: String? = null
        var acceptHeaders: List<String>? = null
        val client = HttpClient(
            MockEngine { request ->
                cacheControl = request.headers[HttpHeaders.CacheControl]
                acceptHeaders = request.headers.getAll(HttpHeaders.Accept)
                respond("""{"rev":[1,0]}""", HttpStatusCode.OK)
            },
        ) {
            installDeviceHttpClientDefaults()
        }
        client.use {
            val bytes = fetchDownloadBytes(it, "http://192.168.1.50/cfg.json")
            assertEquals("no-cache", cacheControl)
            assertEquals(listOf(ContentType.Any.toString()), acceptHeaders)
            assertEquals("""{"rev":[1,0]}""", bytes.decodeToString())
        }
    }

    @Test
    fun `fetchDownloadBytes throws IOException on non-success HTTP status`() = runTest {
        val client = HttpClient(
            MockEngine { respond("Not Found", HttpStatusCode.NotFound) },
        )
        client.use {
            try {
                fetchDownloadBytes(it, "http://192.168.1.50/missing.json")
                fail<Unit>("Expected IOException for HTTP 404")
            } catch (error: IOException) {
                assertTrue(error.message.orEmpty().contains("404"))
            }
        }
    }
}
