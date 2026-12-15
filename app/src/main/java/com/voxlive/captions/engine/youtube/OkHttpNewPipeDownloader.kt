package com.voxlive.captions.engine.youtube

import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import java.util.concurrent.TimeUnit

class OkHttpNewPipeDownloader : Downloader() {

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    override fun execute(request: Request): Response {
        val httpMethod = request.httpMethod()
        val url = request.url()
        val headers = request.headers()
        val dataToSend = request.dataToSend()

        val body = if (dataToSend != null) {
            dataToSend.toRequestBody(null)
        } else if (httpMethod == "POST" || httpMethod == "PUT") {
            ByteArray(0).toRequestBody("application/octet-stream".toMediaTypeOrNull())
        } else {
            null
        }

        val reqBuilder = okhttp3.Request.Builder()
            .url(url)
            .method(httpMethod, body)
            .header("User-Agent", USER_AGENT)

        headers.forEach { (headerName, headerValues) ->
            if (headerValues.size > 1) {
                reqBuilder.removeHeader(headerName)
                headerValues.forEach { value -> reqBuilder.addHeader(headerName, value) }
            } else if (headerValues.size == 1) {
                reqBuilder.header(headerName, headerValues[0])
            }
        }

        client.newCall(reqBuilder.build()).execute().use { res ->
            if (res.code == 429) {
                throw ReCaptchaException("Rate-limited by YouTube (HTTP 429). Try again shortly.", url)
            }
            val responseBody = res.body?.string()
            val latestUrl = res.request.url.toString()
            return Response(
                res.code,
                res.message,
                res.headers.toMultimap(),
                responseBody,
                latestUrl
            )
        }
    }

    /** Fetches raw text (subtitles) with 1 automatic backoff retry on HTTP 429 / 503. */
    suspend fun fetchText(url: String): String {
        val delays = listOf(0L, 650L)
        var lastError: Exception? = null
        for (waitMs in delays) {
            if (waitMs > 0L) delay(waitMs)
            try {
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .get()
                    .header("User-Agent", USER_AGENT)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (res.code == 429 || res.code == 503) {
                        lastError = IllegalStateException(
                            if (res.code == 429) "YouTube rate-limited this caption track (HTTP 429). Switch to on-device translate or retry."
                            else "Subtitle server busy (HTTP 503)."
                        )
                        return@use
                    }
                    if (!res.isSuccessful) {
                        throw IllegalStateException("Subtitle fetch failed (HTTP ${res.code})")
                    }
                    return res.body?.string().orEmpty()
                }
            } catch (e: Exception) {
                lastError = e
                if (e.message?.contains("HTTP 404") == true) throw e
            }
        }
        throw lastError ?: IllegalStateException("Could not download subtitle track.")
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
