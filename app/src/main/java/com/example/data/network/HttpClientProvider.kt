package com.example.data.network

import com.example.security.CricPlayIntegrityGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object HttpClientProvider {
    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

    private val sharedCookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isEmpty()) return
            val existing = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
            cookies.forEach { existing[it.name] = it }
            cookieStore[url.host] = existing.values.toList()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val valid = cookieStore[url.host].orEmpty().filter { it.expiresAt >= now }
            if (valid.size != (cookieStore[url.host]?.size ?: 0)) {
                cookieStore[url.host] = valid
            }
            return valid
        }
    }

    private val securityInterceptor = Interceptor { chain ->
        if (CricPlayIntegrityGuard.isTampered()) {
            throw IOException("Security verification failed")
        }
        chain.proceed(chain.request())
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(sharedCookieJar)
            .addInterceptor(securityInterceptor)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val fastClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    val http1Client: OkHttpClient by lazy {
        client.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .build()
    }

    class HttpStatusException(val code: Int, message: String) : IOException("HTTP $code: $message")

    suspend fun getString(
        url: String,
        headers: Map<String, String> = emptyMap(),
        useFastClient: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder()
            .url(url.trim())
            .header("User-Agent", headers["User-Agent"] ?: DEFAULT_USER_AGENT)
            .header("Accept", headers["Accept"] ?: "application/json, text/plain, */*")
        headers.forEach { (k, v) ->
            if (!k.equals("User-Agent", ignoreCase = true) &&
                !k.equals("Accept", ignoreCase = true) &&
                v.isNotBlank()
            ) {
                builder.header(k, v)
            }
        }
        val activeClient = if (useFastClient) fastClient else client
        activeClient.newCall(builder.get().build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpStatusException(response.code, response.message)
            }
            response.body?.string() ?: ""
        }
    }

    suspend fun getStringOrNull(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): String? = runCatching { getString(url, headers) }.getOrNull()

    suspend fun postJson(
        url: String,
        jsonBody: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", headers["User-Agent"] ?: DEFAULT_USER_AGENT)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
        headers.forEach { (k, v) ->
            if (!k.equals("User-Agent", ignoreCase = true) && v.isNotBlank()) {
                builder.header(k, v)
            }
        }
        val request = builder
            .post(jsonBody.toRequestBody(mediaType))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            response.body?.string() ?: ""
        }
    }
}
