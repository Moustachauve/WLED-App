package ca.cgagnier.wlednativeandroid.service.api

import ca.cgagnier.wlednativeandroid.model.Device
import ca.cgagnier.wlednativeandroid.model.wledapi.DeviceConfig
import ca.cgagnier.wlednativeandroid.model.wledapi.Info
import ca.cgagnier.wlednativeandroid.model.wledapi.JsonPost
import ca.cgagnier.wlednativeandroid.model.wledapi.State
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import ca.cgagnier.wlednativeandroid.shared.fileSystem as defaultFileSystem

/**
 * HTTP API of a single WLED device.
 *
 * Non-2xx responses are reported through [ApiResponse]. Transport failures (timeouts, unreachable
 * host, malformed JSON, ...) are thrown. Every member is annotated with `@Throws(Exception::class)`
 * so that these failures surface as Swift errors on iOS instead of terminating the process, which
 * is what Kotlin/Native does for undeclared exceptions crossing into Objective-C/Swift.
 */
interface DeviceApi {
    @Throws(Exception::class)
    suspend fun getInfo(): ApiResponse<Info>

    @Throws(Exception::class)
    suspend fun getConfig(): ApiResponse<DeviceConfig>

    @Throws(Exception::class)
    suspend fun postJson(state: JsonPost): ApiResponse<State>

    @Throws(Exception::class)
    suspend fun updateDevice(
        fileData: ByteArray,
        fileName: String,
        skipValidation: Boolean = false,
    ): ApiResponse<String>
}

@Throws(Exception::class)
suspend fun DeviceApi.updateDevice(
    binaryPath: Path,
    fs: FileSystem = defaultFileSystem,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    skipValidation: Boolean = false,
): ApiResponse<String> {
    val bytes = withContext(ioDispatcher) {
        fs.read(binaryPath) { readByteArray() }
    }
    return updateDevice(bytes, binaryPath.name, skipValidation)
}

class KtorDeviceApi(
    private val baseUrl: String,
    private val httpClient: HttpClient,
    private val timeoutMillis: Long? = null,
) : DeviceApi {

    private fun normalizeUrl(path: String): String {
        val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val relative = if (path.startsWith("/")) path.drop(1) else path
        return "$base$relative"
    }

    private fun HttpRequestBuilder.applyTimeout() {
        val customTimeout = timeoutMillis ?: return
        timeout {
            requestTimeoutMillis = customTimeout
            connectTimeoutMillis = customTimeout
            socketTimeoutMillis = customTimeout
        }
    }

    @Throws(Exception::class)
    override suspend fun getInfo(): ApiResponse<Info> {
        val response = httpClient.get(normalizeUrl("json/info")) {
            applyTimeout()
        }
        return if (response.status.isSuccess()) {
            ApiResponse(code = response.status.value, body = response.body<Info>())
        } else {
            ApiResponse(code = response.status.value, errorBody = response.bodyAsText())
        }
    }

    @Throws(Exception::class)
    override suspend fun getConfig(): ApiResponse<DeviceConfig> {
        val response = httpClient.get(normalizeUrl("json/cfg")) {
            applyTimeout()
        }
        return if (response.status.isSuccess()) {
            ApiResponse(code = response.status.value, body = response.body<DeviceConfig>())
        } else {
            ApiResponse(code = response.status.value, errorBody = response.bodyAsText())
        }
    }

    @Throws(Exception::class)
    override suspend fun postJson(state: JsonPost): ApiResponse<State> {
        val response = httpClient.post(normalizeUrl("json/state")) {
            applyTimeout()
            contentType(ContentType.Application.Json)
            setBody(state)
        }
        return if (response.status.isSuccess()) {
            ApiResponse(code = response.status.value, body = response.body<State>())
        } else {
            ApiResponse(code = response.status.value, errorBody = response.bodyAsText())
        }
    }

    @Throws(Exception::class)
    override suspend fun updateDevice(
        fileData: ByteArray,
        fileName: String,
        skipValidation: Boolean,
    ): ApiResponse<String> {
        val boundary = generateMultipartBoundary()
        val bodyBytes = buildMultipartFirmwareBody(boundary, fileName, fileData, skipValidation)
        // Use ByteArrayContent instead of streaming WriteChannelContent so Darwin sends an NSData
        // body with an explicit Content-Length rather than chunked Transfer-Encoding (unsupported by ESP32).
        val response = httpClient.post(normalizeUrl("update")) {
            applyTimeout()
            setBody(
                ByteArrayContent(
                    bytes = bodyBytes,
                    contentType = ContentType.MultiPart.FormData.withParameter("boundary", boundary),
                ),
            )
        }
        val text = response.bodyAsText()
        return if (response.status.isSuccess()) {
            ApiResponse(code = response.status.value, body = text)
        } else {
            ApiResponse(code = response.status.value, errorBody = text)
        }
    }

    private fun generateMultipartBoundary(): String = buildString {
        append("----WledFormBoundary")
        append(Random.nextLong().toULong().toString(HEX_RADIX))
        append(Random.nextLong().toULong().toString(HEX_RADIX))
    }

    private fun buildMultipartFirmwareBody(
        boundary: String,
        fileName: String,
        fileData: ByteArray,
        skipValidation: Boolean,
    ): ByteArray {
        // ESPAsyncWebServer reads filename="..." up to the next quote without unescaping
        // backslashes, so strip CR/LF and quotes rather than backslash-escaping.
        val safeFileName = fileName.filterNot { it == '\r' || it == '\n' || it == '"' }
        return Buffer().apply {
            if (skipValidation) {
                // Must precede the binary "file" part so WLED's streaming upload handler
                // sees request->getParam("skipValidation", true) on chunk 0.
                writeUtf8("--$boundary\r\n")
                writeUtf8("Content-Disposition: form-data; name=\"skipValidation\"\r\n")
                writeUtf8("\r\n")
                writeUtf8("1\r\n")
            }
            writeUtf8("--$boundary\r\n")
            writeUtf8("Content-Disposition: form-data; name=\"file\"; filename=\"$safeFileName\"\r\n")
            writeUtf8("Content-Type: application/octet-stream\r\n")
            writeUtf8("\r\n")
            write(fileData)
            writeUtf8("\r\n--$boundary--\r\n")
        }.readByteArray()
    }

    private companion object {
        const val HEX_RADIX = 16
    }
}

val defaultJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
    coerceInputValues = true
    encodeDefaults = true
}

/**
 * Factory for creating instances of DeviceApi.
 *
 * Since the base URL is dynamic per device, we can't provide a singleton instance.
 * Instead, we provide this factory to create a new DeviceApi on-demand.
 *
 * @param defaultHttpClient The HttpClient instance to use for underlying HTTP transport.
 */
class DeviceApiFactory(private val defaultHttpClient: HttpClient) {

    /**
     * Create a new DeviceApi instance from a device address.
     *
     * @param address The address of a device to create the API for.
     */
    fun create(address: String): DeviceApi {
        val baseUrl = normalizeAddress(address)
        return KtorDeviceApi(baseUrl, defaultHttpClient)
    }

    /**
     * Create a new DeviceApi instance for a device.
     *
     * @param device The device to create the API for.
     */
    fun create(device: Device): DeviceApi = create(device.getDeviceUrl())

    /**
     * Create a new DeviceApi instance with a per-request custom timeout, reusing
     * [defaultHttpClient] without cloning the client or leaking engine child jobs.
     *
     * @param address The address of a device to create the API for.
     * @param timeout The custom timeout in seconds.
     */
    fun create(address: String, timeout: Long): DeviceApi = KtorDeviceApi(
        baseUrl = normalizeAddress(address),
        httpClient = defaultHttpClient,
        timeoutMillis = timeout * MILLIS_PER_SECOND,
    )

    /**
     * Create a new DeviceApi instance with a custom timeout.
     *
     * @param device The device to create the API for.
     * @param timeout The custom timeout in seconds.
     */
    fun create(device: Device, timeout: Long): DeviceApi = create(device.getDeviceUrl(), timeout)

    private fun normalizeAddress(address: String): String =
        if (!address.startsWith("http://") && !address.startsWith("https://")) {
            "http://$address/"
        } else {
            address
        }

    companion object {
        const val MILLIS_PER_SECOND = 1000L
        const val PING_INTERVAL_SECONDS = 30

        /** Default connect/read timeout for device requests, shared by the Android and iOS clients. */
        const val DEFAULT_TIMEOUT_SECONDS = 30L
    }
}
