package com.example.data

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface ExternalProviderResult {
    data class NotConfigured(val reason: String) : ExternalProviderResult
    data class Progress(val percent: Int, val stage: String) : ExternalProviderResult
    data class Success(val videoFile: File, val providerLabel: String) : ExternalProviderResult
    data class Failure(val errorMessage: String) : ExternalProviderResult
}

/**
 * Zero-secret external video provider connector.
 *
 * No third-party provider API keys are ever compiled into the APK. Instead, creators can point
 * the app to their own authenticated HTTPS backend function (e.g. Firebase Cloud Functions / Cloud Run)
 * which attaches private provider keys server-side after verifying the caller's Firebase ID token.
 */
class ExternalVideoProviderClient(
    private val context: Context,
    private val authProvider: () -> FirebaseAuth? = { runCatching { Firebase.auth }.getOrNull() }
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun isValidProxyUrl(proxyUrl: String): Boolean {
        val trimmed = proxyUrl.trim()
        return trimmed.startsWith("https://") && trimmed.length > 10 && !trimmed.contains(" ")
    }

    fun getEndpointHost(proxyUrl: String): String {
        val clean = proxyUrl.trim()
        if (!isValidProxyUrl(clean)) return "Awaiting Backend Setup"
        return clean.removePrefix("https://").substringBefore("/")
    }

    suspend fun generateVideo(
        proxyUrl: String,
        prompt: String,
        aspectRatio: String,
        durationSeconds: Int,
        onProgress: (Int, String) -> Unit
    ): ExternalProviderResult = withContext(Dispatchers.IO) {
        val endpoint = proxyUrl.trim()
        if (!isValidProxyUrl(endpoint)) {
            return@withContext ExternalProviderResult.NotConfigured(
                "No secure backend proxy URL configured. Private video provider keys are never stored in the APK. Configure an HTTPS Cloud Function endpoint or switch to On-Device MediaCodec rendering."
            )
        }

        val idToken = runCatching {
            authProvider()?.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()

        if (idToken.isNullOrBlank()) {
            return@withContext ExternalProviderResult.Failure(
                "Google Sign-In session expired. Please re-authenticate to invoke your secure backend."
            )
        }

        try {
            val host = getEndpointHost(endpoint)
            onProgress(10, "Submitting authenticated job to $host...")

            val payload = JSONObject().apply {
                put("prompt", prompt)
                put("aspectRatio", aspectRatio)
                put("durationSeconds", durationSeconds)
            }.toString()

            val submitBody = executeWithRetry(maxAttempts = 3) {
                currentCoroutineContext().ensureActive()
                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("Authorization", "Bearer $idToken")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw HttpStatusException(resp.code, body.take(240))
                    }
                    body
                }
            }

            val submitJson = JSONObject(submitBody)
            val directVideoUrl = extractVideoUrl(submitJson)
            if (directVideoUrl != null) {
                onProgress(85, "Downloading rendered MP4...")
                val outFile = downloadMp4(directVideoUrl)
                onProgress(100, "Backend render complete")
                return@withContext ExternalProviderResult.Success(outFile, host)
            }

            val statusUrl = submitJson.optString("status_url")
            val responseUrl = submitJson.optString("response_url")
            if (statusUrl.isBlank() || !statusUrl.startsWith("https://")) {
                return@withContext ExternalProviderResult.Failure(
                    "Backend response did not include a valid HTTPS video URL or status_url."
                )
            }

            for (attempt in 1..40) {
                currentCoroutineContext().ensureActive()
                delay(3_000L)
                val pollProgress = (15 + attempt * 2).coerceAtMost(85)
                onProgress(pollProgress, "Cloud GPU rendering (${attempt * 3}s)...")

                val pollBody = executeWithRetry(maxAttempts = 2) {
                    val pollReq = Request.Builder()
                        .url(statusUrl)
                        .addHeader("Authorization", "Bearer $idToken")
                        .get()
                        .build()
                    httpClient.newCall(pollReq).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) throw HttpStatusException(resp.code, body.take(200))
                        body
                    }
                }

                val statusJson = JSONObject(pollBody)
                val status = statusJson.optString("status").uppercase()
                if (status == "COMPLETED" || status == "SUCCEEDED") {
                    val fetchUrl = responseUrl.takeIf { it.startsWith("https://") } ?: statusUrl
                    val resultBody = executeWithRetry(maxAttempts = 2) {
                        val resultReq = Request.Builder()
                            .url(fetchUrl)
                            .addHeader("Authorization", "Bearer $idToken")
                            .get()
                            .build()
                        httpClient.newCall(resultReq).execute().use { resp ->
                            val body = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) throw HttpStatusException(resp.code, body.take(200))
                            body
                        }
                    }
                    val videoUrl = extractVideoUrl(JSONObject(resultBody))
                        ?: return@withContext ExternalProviderResult.Failure("Backend completed without an MP4 URL.")
                    onProgress(92, "Downloading rendered MP4...")
                    val file = downloadMp4(videoUrl)
                    onProgress(100, "Backend render complete")
                    return@withContext ExternalProviderResult.Success(file, host)
                } else if (status == "FAILED" || status == "ERROR") {
                    return@withContext ExternalProviderResult.Failure(
                        statusJson.optString("error", "Backend video job failed.")
                    )
                }
            }

            ExternalProviderResult.Failure("External backend timed out after 120s.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpStatusException) {
            ExternalProviderResult.Failure("Backend rejected request (HTTP ${e.code}): ${e.body}")
        } catch (e: Exception) {
            ExternalProviderResult.Failure(e.localizedMessage ?: "Secure backend request failed.")
        }
    }

    private suspend fun <T> executeWithRetry(maxAttempts: Int, block: suspend () -> T): T {
        var lastError: Exception? = null
        for (attempt in 1..maxAttempts) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HttpStatusException) {
                if (e.code in 400..499 && e.code != 429) throw e
                lastError = e
            } catch (e: IOException) {
                lastError = e
            }
            if (attempt < maxAttempts) {
                delay(attempt * 1_500L)
            }
        }
        throw lastError ?: IllegalStateException("Network retry exhausted")
    }

    private fun extractVideoUrl(json: JSONObject): String? {
        json.optJSONObject("video")?.optString("url")?.takeIf { it.startsWith("https://") }?.let { return it }
        json.optString("video_url").takeIf { it.startsWith("https://") }?.let { return it }
        json.optString("output_url").takeIf { it.startsWith("https://") }?.let { return it }
        return null
    }

    private fun downloadMp4(url: String): File {
        val outDir = File(context.cacheDir, "voxora_renders").apply { mkdirs() }
        val outFile = File(outDir, "ext_render_${System.currentTimeMillis()}.mp4")
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Failed to download MP4 (HTTP ${resp.code})")
            resp.body?.byteStream()?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: error("Empty MP4 body")
        }
        return outFile
    }

    private class HttpStatusException(val code: Int, val body: String) : Exception("HTTP $code")
}
