package com.songtrivia.data

import com.songtrivia.detect.TrackInfo
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Asks the trivia server about one track. Throws [java.io.IOException] when the server can't be reached. */
fun interface TriviaApi {
    suspend fun fetch(track: TrackInfo): TriviaResult
}

/** [TriviaApi] over HTTPS. Never logs the key or the URL. */
class HttpTriviaApi(
    private val config: TriviaConfig,
    private val timeoutMs: Int = 30_000,
) : TriviaApi {
    override suspend fun fetch(track: TrackInfo): TriviaResult = withContext(Dispatchers.IO) {
        val conn = URL("${config.url}/v1/trivia").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("X-App-Key", config.appKey)
            conn.outputStream.use { it.write(TriviaJson.requestBody(track).toByteArray()) }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.use { it.readBytes().decodeToString() }.orEmpty()
            when (val result = TriviaJson.parse(body)) {
                is TriviaResult.Error -> if (code != 200 && result.message == "bad reply") TriviaResult.Error("HTTP $code") else result
                else -> result
            }
        } finally {
            conn.disconnect()
        }
    }
}
