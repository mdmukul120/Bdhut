package com.example.data.youtube

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.example.data.network.HttpClientProvider
import com.example.security.EndpointVault
import com.example.ui.player.PlaybackEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToLong

data class SsFormatOption(
    val id: String,
    val label: String,
    val ext: String,
    val quality: String,
    val qualityNumber: Int,
    val isAudio: Boolean,
    val hasAudio: Boolean,
    val isConverterUI: Boolean,
    val fileSizeBytes: Long,
    val url: String
)

sealed interface SsYouTubeFetchResult {
    data class Success(
        val videoId: String,
        val title: String,
        val durationText: String,
        val thumbUrl: String?,
        val formats: List<SsFormatOption>
    ) : SsYouTubeFetchResult

    data class CaptchaRequired(
        val captchaToken: String,
        val hash: String,
        val imageUrl: String
    ) : SsYouTubeFetchResult

    data class Error(val message: String) : SsYouTubeFetchResult
}

sealed interface YouTubeDownloadProgress {
    data class Resolving(val statusText: String) : YouTubeDownloadProgress
    data class Converting(val percent: Int, val stepLabel: String) : YouTubeDownloadProgress
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : YouTubeDownloadProgress

    data class Completed(
        val contentUri: Uri,
        val fileName: String,
        val sizeBytes: Long,
        val mimeType: String,
        val isAudio: Boolean
    ) : YouTubeDownloadProgress

    data class Failed(val message: String) : YouTubeDownloadProgress
}

object SsYouTubeDownloadRepository {

    private val CONVERT_ENDPOINT: String get() = com.example.security.EndpointVault.ssyt_convert()
    private val CAPTCHA_API_ENDPOINT: String get() = com.example.security.EndpointVault.ssyt_captcha_api()
    private val CAPTCHA_IMAGE_BASE: String get() = com.example.security.EndpointVault.ssyt_captcha_img()
    private val MSEC_ENDPOINT: String get() = com.example.security.EndpointVault.ssyt_msec()
    private val SSYT_PAGE_URL: String get() = com.example.security.EndpointVault.ssyt_page()
    private val SSYT_ORIGIN: String get() = com.example.security.EndpointVault.ssyt_origin()
    private val SSYT_REFERER: String get() = com.example.security.EndpointVault.ssyt_referer()

    private const val PREFS_NAME = "cricplay_ssyt_prefs"
    private const val KEY_WH_TOKEN = "wh_token"

    private const val FALLBACK_BUNDLE_TS = 1796891267037L
    private val FALLBACK_HASH_SECRET: String get() = com.example.security.EndpointVault.ssyt_secret()

    private val apiClient: OkHttpClient by lazy {
        HttpClientProvider.client.newBuilder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val noRedirectClient: OkHttpClient by lazy {
        apiClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        HttpClientProvider.client.newBuilder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun getSavedToken(context: Context): String? {
        val appCtx = context.applicationContext
        val raw = appCtx
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WH_TOKEN, null)
            ?: return null
        return com.example.security.CricPlaySecureStorage
            .decryptText(appCtx, KEY_WH_TOKEN, raw)
            .trim()
            .takeIf { it.isNotBlank() }
    }

    private fun saveToken(context: Context, token: String?) {
        val appCtx = context.applicationContext
        val editor = appCtx
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
        if (token.isNullOrBlank()) {
            editor.remove(KEY_WH_TOKEN)
        } else {
            val sealed = com.example.security.CricPlaySecureStorage
                .encryptText(appCtx, KEY_WH_TOKEN, token.trim())
            editor.putString(KEY_WH_TOKEN, sealed)
        }
        editor.apply()
    }

    suspend fun fetchFormats(
        context: Context,
        videoId: String,
        fallbackTitle: String = "",
        fallbackThumb: String? = null
    ): SsYouTubeFetchResult = withContext(Dispatchers.IO) {
        val targetUrl = "https://www.youtube.com/watch?v=$videoId"
        val appContext = context.applicationContext

        // 1) Try fast pure-Kotlin signed request
        val fastBody = buildFastSignedJson(targetUrl)
        val firstResp = executeConvertPost(appContext, fastBody)

        when (firstResp) {
            is ConvertHttpOutcome.Success -> {
                val parsed = parseConvertSuccess(
                    json = firstResp.json,
                    videoId = videoId,
                    fallbackTitle = fallbackTitle,
                    fallbackThumb = fallbackThumb
                )
                if (parsed != null) return@withContext parsed
                // If invalid_request / info == -1, fall through to dynamic WebView signer
            }
            is ConvertHttpOutcome.Captcha -> {
                return@withContext fetchCaptchaChallenge()
            }
            is ConvertHttpOutcome.HardError -> {
                return@withContext SsYouTubeFetchResult.Error(firstResp.message)
            }
        }

        // 2) Fallback: fetch latest getSignedRequestBody-*.js from en.ssyoutube.com/1ab/ & execute in WebView
        val webViewSignedBody = signViaDynamicWebView(appContext, targetUrl)
        if (webViewSignedBody != null) {
            when (val retryResp = executeConvertPost(appContext, webViewSignedBody)) {
                is ConvertHttpOutcome.Success -> {
                    val parsed = parseConvertSuccess(
                        json = retryResp.json,
                        videoId = videoId,
                        fallbackTitle = fallbackTitle,
                        fallbackThumb = fallbackThumb
                    )
                    if (parsed != null) return@withContext parsed
                }
                is ConvertHttpOutcome.Captcha -> {
                    return@withContext fetchCaptchaChallenge()
                }
                is ConvertHttpOutcome.HardError -> {
                    return@withContext SsYouTubeFetchResult.Error(retryResp.message)
                }
            }
        }

        SsYouTubeFetchResult.Error("Unable to load download links from ssyoutube for this video.")
    }

    suspend fun verifyCaptcha(
        context: Context,
        userInput: String,
        hash: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val formBody = FormBody.Builder()
                .add("value", userInput.trim())
                .add("hash", hash)
                .build()
            val req = Request.Builder()
                .url(CAPTCHA_API_ENDPOINT)
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Origin", SSYT_ORIGIN)
                .header("Referer", SSYT_REFERER)
                .post(formBody)
                .build()
            apiClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IOException("Verification failed (HTTP ${resp.code})")
                }
                val json = JSONObject(raw)
                val token = json.optString("result", "").trim()
                if (token.isNotEmpty()) {
                    saveToken(context, token)
                    true
                } else {
                    false
                }
            }
        }
    }

    suspend fun refreshCaptcha(): SsYouTubeFetchResult = withContext(Dispatchers.IO) {
        fetchCaptchaChallenge()
    }

    suspend fun downloadFormat(
        context: Context,
        title: String,
        format: SsFormatOption,
        onProgress: (YouTubeDownloadProgress) -> Unit
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        try {
            onProgress(YouTubeDownloadProgress.Resolving("Preparing ${format.label}…"))

            val resolvedDownloadUrl = if (format.isConverterUI) {
                resolveConverterUiDownloadUrl(format.url) { pct, stepLabel ->
                    onProgress(YouTubeDownloadProgress.Converting(pct, stepLabel))
                }
            } else {
                format.url
            }

            if (resolvedDownloadUrl.isBlank()) {
                onProgress(YouTubeDownloadProgress.Failed("Download server did not provide a file URL."))
                return@withContext
            }

            onProgress(YouTubeDownloadProgress.Resolving("Connecting to download server…"))
            streamFileToDownloads(
                context = appContext,
                url = resolvedDownloadUrl,
                title = title,
                format = format,
                onProgress = onProgress
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            onProgress(
                YouTubeDownloadProgress.Failed(
                    t.message?.takeIf { it.isNotBlank() } ?: "Download failed"
                )
            )
        }
    }

    private sealed interface ConvertHttpOutcome {
        data class Success(val json: JSONObject) : ConvertHttpOutcome
        data object Captcha : ConvertHttpOutcome
        data class HardError(val message: String) : ConvertHttpOutcome
    }

    private fun executeConvertPost(context: Context, signedJsonBody: String): ConvertHttpOutcome {
        val token = getSavedToken(context)
        val reqBuilder = Request.Builder()
            .url(CONVERT_ENDPOINT)
            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Content-Type", "application/json")
            .header("Origin", SSYT_ORIGIN)
            .header("Referer", SSYT_REFERER)
            .post(signedJsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))

        if (!token.isNullOrBlank()) {
            reqBuilder.header("x-token", token)
        }

        return try {
            apiClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 422 || raw.contains("CAPTCHA_REQUIRED", ignoreCase = true)) {
                    saveToken(context, null)
                    return ConvertHttpOutcome.Captcha
                }
                if (!resp.isSuccessful) {
                    return ConvertHttpOutcome.HardError("Server returned HTTP ${resp.code}")
                }
                val json = runCatching { JSONObject(raw) }.getOrNull()
                    ?: return ConvertHttpOutcome.HardError("Invalid response from server")
                if (json.optInt("info", 0) == -1 &&
                    json.optString("code", "").contains("invalid_request", ignoreCase = true)
                ) {
                    // Signal caller to try dynamic WebView signer
                    return ConvertHttpOutcome.Success(json)
                }
                ConvertHttpOutcome.Success(json)
            }
        } catch (t: Throwable) {
            ConvertHttpOutcome.HardError(t.message ?: "Network error contacting ssyoutube")
        }
    }

    private fun fetchCaptchaChallenge(): SsYouTubeFetchResult {
        return try {
            val req = Request.Builder()
                .url(CAPTCHA_API_ENDPOINT)
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Origin", SSYT_ORIGIN)
                .header("Referer", SSYT_REFERER)
                .get()
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return SsYouTubeFetchResult.Error("Captcha challenge failed (HTTP ${resp.code})")
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val captcha = json.optString("captcha", "").trim()
                val hash = json.optString("hash", "").trim()
                if (captcha.isEmpty() || hash.isEmpty()) {
                    return SsYouTubeFetchResult.Error("Empty captcha challenge returned")
                }
                val imgUrl = "$CAPTCHA_IMAGE_BASE?captcha=${URLEncoder.encode(captcha, "UTF-8")}"
                SsYouTubeFetchResult.CaptchaRequired(
                    captchaToken = captcha,
                    hash = hash,
                    imageUrl = imgUrl
                )
            }
        } catch (t: Throwable) {
            SsYouTubeFetchResult.Error(t.message ?: "Failed to load verification challenge")
        }
    }

    internal fun buildFastSignedJson(targetUrl: String): String {
        val serverMsecSec = runCatching {
            val req = Request.Builder()
                .url(MSEC_ENDPOINT)
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .header("Referer", SSYT_REFERER)
                .get()
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    JSONObject(resp.body?.string().orEmpty()).optDouble("msec", 0.0)
                } else 0.0
            }
        }.getOrDefault(0.0)

        val nowMs = System.currentTimeMillis()
        val rawTsc = if (serverMsecSec > 0.0) {
            val serverMs = (serverMsecSec * 1000.0).roundToLong()
            val diff = nowMs - serverMs
            if (abs(diff) < 60_000L) 0L else diff
        } else {
            0L
        }
        val ts = nowMs - rawTsc
        return buildSignedJsonWithParams(
            targetUrl = targetUrl,
            ts = ts,
            bundleTs = FALLBACK_BUNDLE_TS,
            tsc = rawTsc,
            hashSecret = FALLBACK_HASH_SECRET
        )
    }

    internal fun buildSignedJsonWithParams(
        targetUrl: String,
        ts: Long,
        bundleTs: Long,
        tsc: Long,
        hashSecret: String
    ): String {
        // Match JavaScript JSON.stringify({ target_url }) exactly (does NOT escape '/')
        val sortedPayloadJson = """{"target_url":${jsQuoteString(targetUrl)}}"""
        val signature = sha256Hex("$sortedPayloadJson$ts$hashSecret")
        return """{"target_url":${jsQuoteString(targetUrl)},"ts":$ts,"_ts":$bundleTs,"_tsc":$tsc,"_s":"$signature"}"""
    }

    internal fun jsQuoteString(value: String): String {
        val sb = StringBuilder(value.length + 4)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch < ' ') {
                        sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    internal fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(Character.forDigit(v ushr 4, 16))
            hex.append(Character.forDigit(v and 0x0F, 16))
        }
        return hex.toString()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun signViaDynamicWebView(context: Context, targetUrl: String): String? {
        val signerModuleCode = withContext(Dispatchers.IO) {
            runCatching {
                val html = HttpClientProvider.getString(SSYT_PAGE_URL)
                val appJsPath = Regex("""(/build/[^"'\s]+/assets/app-[^"'\s]+\.js)""")
                    .find(html)?.groupValues?.getOrNull(1) ?: return@runCatching null
                val appJs = HttpClientProvider.getString("$SSYT_ORIGIN$appJsPath")
                val signerFile = Regex("""(getSignedRequestBody-[^"'\s]+\.js)""")
                    .find(appJs)?.groupValues?.getOrNull(1) ?: return@runCatching null
                val baseDir = appJsPath.substringBeforeLast('/')
                val rawSigner = HttpClientProvider.getString("$SSYT_ORIGIN$baseDir/$signerFile")
                // Strip ES module export so it can run in an inline <script> on origin https://en.ssyoutube.com/1ab/
                rawSigner.replace(Regex("""export\s*\{\s*w\s+as\s+default\s*\}\s*;?"""), "window.__cpSignPromise = w;")
            }.getOrNull()
        } ?: return null

        val quotedTargetUrl = jsQuoteString(targetUrl)
        val htmlWrapper = """
            <!doctype html>
            <html>
            <head><meta charset="utf-8"></head>
            <body>
            <script>$signerModuleCode</script>
            <script>
              (async function() {
                try {
                  var signer = await window.__cpSignPromise;
                  var body = await signer({ target_url: $quotedTargetUrl });
                  if (window.CpSsBridge) {
                    window.CpSsBridge.onSigned(JSON.stringify(body));
                  }
                } catch (e) {
                  if (window.CpSsBridge) {
                    window.CpSsBridge.onError(String(e));
                  }
                }
              })();
            </script>
            </body>
            </html>
        """.trimIndent()

        return withTimeoutOrNull(15_000L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    var webView: WebView? = null
                    fun finish(result: String?) {
                        val wv = webView
                        webView = null
                        if (wv != null) {
                            wv.post { PlaybackEnvironment.safeDestroyWebView(wv, "CpSsBridge") }
                        }
                        if (cont.isActive) cont.resume(result)
                    }

                    cont.invokeOnCancellation {
                        val wv = webView
                        webView = null
                        if (wv != null) {
                            wv.post { PlaybackEnvironment.safeDestroyWebView(wv, "CpSsBridge") }
                        }
                    }

                    runCatching {
                        val wv = WebView(context.applicationContext)
                        webView = wv
                        PlaybackEnvironment.configureSafeWebView(
                            webView = wv,
                            userAgent = HttpClientProvider.DEFAULT_USER_AGENT,
                            mediaPlaybackRequiresUserGesture = true,
                            forceSoftwareLayerOnEmulator = true
                        )
                        val bridge = object {
                            @JavascriptInterface
                            fun onSigned(json: String) {
                                finish(json)
                            }

                            @JavascriptInterface
                            fun onError(err: String) {
                                finish(null)
                            }
                        }
                        wv.addJavascriptInterface(bridge, "CpSsBridge")
                        wv.webViewClient = WebViewClient()
                        wv.loadDataWithBaseURL(SSYT_PAGE_URL, htmlWrapper, "text/html", "UTF-8", null)
                    }.onFailure {
                        finish(null)
                    }
                }
            }
        }
    }

    internal fun parseConvertSuccess(
        json: JSONObject,
        videoId: String,
        fallbackTitle: String,
        fallbackThumb: String?
    ): SsYouTubeFetchResult.Success? {
        if (json.optInt("info", 0) == -1) return null
        val urlArr = json.optJSONArray("url") ?: return null
        val meta = json.optJSONObject("meta")
        val title = meta?.optString("title", "")?.takeIf { it.isNotBlank() }
            ?: fallbackTitle.ifBlank { "YouTube Video ($videoId)" }
        val durationText = meta?.optString("duration", "")?.trim().orEmpty()
        val thumbUrl = json.optString("thumb", "").ifBlank { null } ?: fallbackThumb

        val options = mutableListOf<SsFormatOption>()
        for (i in 0 until urlArr.length()) {
            val item = urlArr.optJSONObject(i) ?: continue
            val rawUrl = item.optString("url", "").trim()
            if (rawUrl.isEmpty() || rawUrl.startsWith("#")) continue
            if (item.optBoolean("isDrm", false) || item.optBoolean("isOtf", false)) continue

            val ext = item.optString("ext", "").trim().lowercase(Locale.US)
                .ifBlank { item.optString("type", "mp4").trim().lowercase(Locale.US) }
            val name = item.optString("name", ext.uppercase(Locale.US)).trim()
            val quality = item.optString("quality", item.optString("subname", "")).trim()
            val qualityNum = item.optInt("qualityNumber", 0).takeIf { it > 0 }
                ?: Regex("""(\d+)""").find(quality)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: 0
            val isAudio = ext in setOf("mp3", "m4a", "opus", "aac", "ogg") ||
                item.optString("type", "").equals("mp3", ignoreCase = true) ||
                name.equals("MP3", ignoreCase = true)
            val hasAudio = isAudio || !item.optBoolean("no_audio", false)
            val isConverterUi = item.optBoolean("isConverterUI", false)
            val fileSize = item.optLong("filesize", 0L).takeIf { it > 0L }
                ?: item.optLong("contentLength", 0L).takeIf { it > 0L }
                ?: 0L

            val label = when {
                isAudio && quality.isNotBlank() -> "${quality}kbps ${ext.uppercase(Locale.US)}"
                isAudio -> ext.uppercase(Locale.US)
                quality.isNotBlank() && quality.all { it.isDigit() } -> "${quality}p ${ext.uppercase(Locale.US)}"
                quality.isNotBlank() -> "$quality ${ext.uppercase(Locale.US)}"
                else -> ext.uppercase(Locale.US)
            }

            options.add(
                SsFormatOption(
                    id = "ss_${i}_${ext}_$qualityNum",
                    label = label,
                    ext = ext,
                    quality = quality,
                    qualityNumber = qualityNum,
                    isAudio = isAudio,
                    hasAudio = hasAudio,
                    isConverterUI = isConverterUi,
                    fileSizeBytes = fileSize,
                    url = rawUrl
                )
            )
        }

        if (options.isEmpty()) return null

        val sorted = options.sortedWith(
            compareBy<SsFormatOption>(
                { it.isAudio }, // video first, then audio
                { !it.hasAudio }, // formats with audio first
                { -it.qualityNumber }, // highest quality first
                { it.isConverterUI } // direct links first on ties
            )
        ).distinctBy { "${it.label}_${it.hasAudio}" }

        return SsYouTubeFetchResult.Success(
            videoId = json.optString("id", videoId).ifBlank { videoId },
            title = title,
            durationText = durationText,
            thumbUrl = thumbUrl,
            formats = sorted
        )
    }

    internal suspend fun resolveConverterUiDownloadUrl(
        converterUrl: String,
        onConvertProgress: (Int, String) -> Unit
    ): String {
        val req = Request.Builder()
            .url(converterUrl)
            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            .header("Referer", SSYT_REFERER)
            .get()
            .build()

        val location = noRedirectClient.newCall(req).execute().use { resp ->
            val loc = resp.header("Location")?.trim().orEmpty()
            if (loc.isNotBlank()) loc
            else if (resp.isSuccessful) {
                throw IOException("Converter returned web page instead of task redirect")
            } else {
                throw IOException("Converter server returned HTTP ${resp.code}")
            }
        }

        val baseUri = URI(converterUrl)
        val resolvedLoc = if (location.startsWith("http", ignoreCase = true)) {
            location
        } else {
            baseUri.resolve(location).toString()
        }

        // Direct CDN file redirect (common for MP3 or already-cached MP4)
        val parsedLocUri = URI(resolvedLoc)
        val query = parsedLocUri.rawQuery.orEmpty()
        val taskId = Regex("""(?:^|&)t=([^&]+)""").find(query)?.groupValues?.getOrNull(1)
        if (taskId.isNullOrBlank()) {
            return resolvedLoc
        }

        val origin = "${parsedLocUri.scheme}://${parsedLocUri.authority}"
        val clientUuid = UUID.randomUUID().toString()

        // Touch task
        runCatching {
            val touchReq = Request.Builder()
                .url("$origin/tasks/$taskId/touch?v=$clientUuid")
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .header("Referer", resolvedLoc)
                .post("".toRequestBody(null))
                .build()
            apiClient.newCall(touchReq).execute().close()
        }

        var fallbackUrl: String? = null
        for (attempt in 0 until 100) {
            coroutineContext.ensureActive()
            val statusReq = Request.Builder()
                .url("$origin/tasks/$taskId/status?v=$clientUuid")
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .header("Accept", "application/json")
                .header("Referer", resolvedLoc)
                .get()
                .build()

            val statusJson = apiClient.newCall(statusReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Conversion status failed (HTTP ${resp.code})")
                }
                JSONObject(resp.body?.string().orEmpty())
            }

            val status = statusJson.optString("status", "").trim().lowercase(Locale.US)
            val fb = statusJson.optString("fallbackUrl", "").trim()
            if (fb.isNotBlank()) fallbackUrl = fb

            val downloadUrl = statusJson.optString("downloadUrl", "").trim()
            if (status in setOf("finished", "converted", "completed") && downloadUrl.isNotBlank()) {
                return downloadUrl
            }
            if (status in setOf("failed", "cancelled")) {
                if (!fallbackUrl.isNullOrBlank()) return fallbackUrl
                val err = statusJson.optString("error", "").ifBlank { "Conversion $status" }
                throw IOException(err)
            }

            val dlPct = statusJson.optInt("downloadProgress", 0)
            val cvPct = statusJson.optInt("convertProgress", 0)
            val rawPct = statusJson.optInt("progress", -1)
            val pct = when {
                rawPct >= 0 -> rawPct.coerceIn(0, 99)
                dlPct < 100 -> dlPct.coerceIn(0, 99)
                else -> cvPct.coerceIn(0, 99)
            }
            val stepLabel = statusJson.optString("stepLabel", "").ifBlank {
                if (dlPct < 100) "Fetching stream" else "Converting media"
            }
            onConvertProgress(pct, stepLabel)
            delay(1500L)
        }

        if (!fallbackUrl.isNullOrBlank()) return fallbackUrl
        throw IOException("Conversion timed out. Please try 360p MP4 or try again.")
    }

    private suspend fun streamFileToDownloads(
        context: Context,
        url: String,
        title: String,
        format: SsFormatOption,
        onProgress: (YouTubeDownloadProgress) -> Unit
    ) {
        val cleanExt = format.ext.ifBlank { if (format.isAudio) "mp3" else "mp4" }
        val mimeType = when (cleanExt) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "webm" -> "video/webm"
            else -> "video/mp4"
        }
        val safeBase = title
            .replace(Regex("""[^\p{L}\p{N}._\- ]"""), " ")
            .replace(Regex("""\s+"""), "_")
            .trim('_')
            .take(64)
            .ifBlank { "CricPlay_Video" }
        val qualTag = format.quality.replace(Regex("""[^a-zA-Z0-9]"""), "")
            .ifBlank { if (format.isAudio) "audio" else "video" }
        val fileName = "${safeBase}_${qualTag}_${System.currentTimeMillis() % 10000}.$cleanExt"

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
            .header("Accept", "*/*")
        if (url.contains(EndpointVault.ssyt_conv_host(), ignoreCase = true)) {
            reqBuilder.header("Referer", EndpointVault.ssyt_conv_ref())
        }

        downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IOException("Empty download stream")
            val totalBytes = body.contentLength()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        "${Environment.DIRECTORY_DOWNLOADS}/CricPlay"
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException("Unable to create file in Downloads")

                var written = 0L
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        written = copyStreamWithProgress(body.byteStream(), out, totalBytes, onProgress)
                    } ?: throw IOException("Unable to write to Downloads")

                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                    onProgress(
                        YouTubeDownloadProgress.Completed(
                            contentUri = uri,
                            fileName = fileName,
                            sizeBytes = written,
                            mimeType = mimeType,
                            isAudio = format.isAudio
                        )
                    )
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                    "CricPlay"
                ).apply { if (!exists()) mkdirs() }
                val dest = File(dir, fileName)
                val part = File(dir, "$fileName.part")
                val written = try {
                    FileOutputStream(part).use { out ->
                        copyStreamWithProgress(body.byteStream(), out, totalBytes, onProgress)
                    }
                } catch (t: Throwable) {
                    runCatching { part.delete() }
                    throw t
                }
                if (dest.exists()) dest.delete()
                if (!part.renameTo(dest)) {
                    part.copyTo(dest, overwrite = true)
                    part.delete()
                }
                val contentUri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
                }.getOrElse { Uri.fromFile(dest) }

                onProgress(
                    YouTubeDownloadProgress.Completed(
                        contentUri = contentUri,
                        fileName = fileName,
                        sizeBytes = written,
                        mimeType = mimeType,
                        isAudio = format.isAudio
                    )
                )
            }
        }
    }

    private suspend fun copyStreamWithProgress(
        input: java.io.InputStream,
        output: java.io.OutputStream,
        totalBytes: Long,
        onProgress: (YouTubeDownloadProgress) -> Unit
    ): Long {
        val buffer = ByteArray(64 * 1024)
        var downloaded = 0L
        var windowBytes = 0L
        var windowStartMs = System.currentTimeMillis()
        var lastEmitMs = 0L
        var checkedMagic = false

        input.use { src ->
            while (true) {
                coroutineContext.ensureActive()
                val read = src.read(buffer)
                if (read == -1) break
                if (!checkedMagic && read > 0) {
                    checkedMagic = true
                    val head = String(buffer, 0, minOf(read, 256), Charsets.UTF_8)
                        .trimStart()
                        .lowercase(Locale.US)
                    if (head.startsWith("<!doctype") || head.startsWith("<html")) {
                        throw IOException("Server returned HTML page instead of media file")
                    }
                }
                output.write(buffer, 0, read)
                downloaded += read
                windowBytes += read

                val now = System.currentTimeMillis()
                val elapsed = now - windowStartMs
                if (now - lastEmitMs >= 350L) {
                    val speed = if (elapsed > 0L) (windowBytes * 1000L) / elapsed else 0L
                    if (elapsed >= 1500L) {
                        windowBytes = 0L
                        windowStartMs = now
                    }
                    onProgress(
                        YouTubeDownloadProgress.Downloading(
                            downloadedBytes = downloaded,
                            totalBytes = totalBytes,
                            speedBytesPerSec = speed
                        )
                    )
                    lastEmitMs = now
                }
            }
            output.flush()
        }
        if (downloaded <= 0L) throw IOException("Downloaded file is empty")
        return downloaded
    }
}
