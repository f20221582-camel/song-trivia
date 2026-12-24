package com.songtrivia.data

import com.songtrivia.detect.TrackInfo
import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetSocketAddress
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HttpTriviaApiTest {
    private data class Seen(val method: String, val path: String, val key: String?, val body: String)

    private lateinit var server: HttpServer
    private lateinit var base: String
    private lateinit var seen: Seen
    private var status = 200
    private var replyBody = ""
    private val track = TrackInfo.from("Kandisa", "Indian Ocean", "Kandisa", 412_000, "pkg")!!

    private fun reply(code: Int, body: String) { status = code; replyBody = body }

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { ex ->
            seen = Seen(ex.requestMethod, ex.requestURI.path, ex.requestHeaders.getFirst("X-App-Key"),
                ex.requestBody.readBytes().decodeToString())
            val bytes = replyBody.toByteArray()
            ex.sendResponseHeaders(status, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
    }

    @After fun stop() = server.stop(0)

    @Test fun postsJsonWithKeyAndParsesReply() = runTest {
        reply(200, """{"status":"no_match"}""")
        val r = HttpTriviaApi(TriviaConfig(base, "secret")).fetch(track)
        assertEquals(TriviaResult.NoMatch, r)
        assertEquals("POST", seen.method)
        assertEquals("/v1/trivia", seen.path)
        assertEquals("secret", seen.key)
        assertEquals("Kandisa", JSONObject(seen.body).getString("title"))
    }

    @Test fun unauthorizedIsAnError() = runTest {
        reply(401, """{"status":"error","message":"unauthorized"}""")
        assertEquals(TriviaResult.Error("unauthorized"), HttpTriviaApi(TriviaConfig(base, "bad")).fetch(track))
    }

    @Test fun nonJsonServerErrorIsAnError() = runTest {
        reply(502, "Bad gateway")
        assertTrue(HttpTriviaApi(TriviaConfig(base, "k")).fetch(track) is TriviaResult.Error)
    }

    @Test(expected = IOException::class) fun unreachableServerThrowsIOException() = runTest {
        server.stop(0)
        HttpTriviaApi(TriviaConfig(base, "k"), timeoutMs = 2_000).fetch(track)
    }
}
