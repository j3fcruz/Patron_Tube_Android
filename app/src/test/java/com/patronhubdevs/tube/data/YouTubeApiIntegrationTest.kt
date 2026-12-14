package com.patronhubdevs.tube.data

import com.patronhubdevs.tube.core.net.RateLimiter
import com.patronhubdevs.tube.core.quota.QuotaTracker
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.repo.YouTubeRepository
import com.patronhubdevs.tube.data.youtube.AccessTokenProvider
import com.patronhubdevs.tube.data.youtube.PlaylistPrivacy
import com.patronhubdevs.tube.data.youtube.SafeSearch
import com.patronhubdevs.tube.data.youtube.SearchResult
import com.patronhubdevs.tube.data.youtube.SearchType
import com.patronhubdevs.tube.data.youtube.YouTubeApi
import com.patronhubdevs.tube.data.youtube.YouTubeMapper
import com.patronhubdevs.tube.data.youtube.YouTubeRemote
import com.patronhubdevs.tube.testing.FakeCoreEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Exercises the real Retrofit interface, kotlinx serialization, YouTubeRemote (quota, retry,
 * dedup, error mapping, token refresh) and YouTubeRepository against a local MockWebServer.
 * These are controlled-fixture tests, NOT live Google API tests.
 */
class YouTubeApiIntegrationTest {
    private lateinit var server: MockWebServer
    private val engine = FakeCoreEngine()
    private val tokens = FakeTokens()

    private fun fixture(name: String) = javaClass.classLoader!!.getResource("fixtures/$name")!!.readText()

    private fun repo(apiKey: String = "test-key", quota: QuotaTracker = QuotaTracker(10_000)): Pair<YouTubeRepository, QuotaTracker> {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/youtube/v3/"))
            .client(OkHttpClient.Builder().readTimeout(2, TimeUnit.SECONDS).retryOnConnectionFailure(false).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build().create(YouTubeApi::class.java)
        val remote = YouTubeRemote({ apiKey }, quota, RateLimiter(capacity = 100, refillPerSecond = 100.0), tokens)
        return YouTubeRepository(api, remote, YouTubeMapper(engine), engine) to quota
    }

    @Before fun setUp() { server = MockWebServer().apply { start() } }
    @After fun tearDown() { server.shutdown() }

    @Test
    fun searchParsesMapsAndDropsInvalidItems() = runTest {
        server.enqueue(MockResponse().setBody(fixture("search_videos.json")))
        val (r, quota) = repo()
        val page = r.search("  never gonna ", SearchType.VIDEO, SafeSearch.STRICT, "PH", null)
        assertEquals("CBkQAA", page.nextPageToken)
        assertEquals(3, page.items.size) // invalid video id dropped
        val video = (page.items[0] as SearchResult.Video).video
        assertEquals("dQw4w9WgXcQ", video.id)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", video.thumbnailUrl)
        val playlist = (page.items[2] as SearchResult.Playlist).playlist
        assertNull("non-https thumbnails are refused", playlist.thumbnailUrl)
        val req = server.takeRequest()
        assertEquals("never gonna", req.requestUrl!!.queryParameter("q"))
        assertEquals("strict", req.requestUrl!!.queryParameter("safeSearch"))
        assertEquals("test-key", req.requestUrl!!.queryParameter("key"))
        assertNull(req.getHeader("Authorization"))
        assertEquals(100, quota.snapshot().unitsUsed)
    }

    @Test
    fun quotaExceededStopsFurtherCallsWithoutNetwork() = runTest {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":{"code":403,"errors":[{"reason":"quotaExceeded"}]}}"""))
        val (r, quota) = repo()
        expectFailure<YouTubeFailure.QuotaExceeded> { r.search("a b", SearchType.VIDEO, SafeSearch.MODERATE, null, null) }
        assertTrue(quota.snapshot().serverExhausted)
        expectFailure<YouTubeFailure.QuotaExceeded> { r.videoDetails("dQw4w9WgXcQ") }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun transientServerErrorIsRetriedForReads() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody("""{"items":[{"id":"dQw4w9WgXcQ","snippet":{"title":"t"},"contentDetails":{"duration":"PT1M"},"status":{"embeddable":false}}]}"""))
        val (r, _) = repo()
        val v = r.videoDetails("dQw4w9WgXcQ")
        assertEquals(60L, v.durationSeconds)
        assertEquals(false, v.embeddable)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun writesAreNeverRetried() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        val (r, _) = repo()
        expectFailure<YouTubeFailure.Server> { r.createPlaylist("t", "", PlaylistPrivacy.PRIVATE) }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun expiredTokenIsInvalidatedAndRetriedOnce() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"code":401,"errors":[{"reason":"authError"}]}}"""))
        server.enqueue(MockResponse().setBody("""{"items":[]}"""))
        val (r, _) = repo()
        r.mySubscriptions(null)
        assertEquals(listOf("token-1"), tokens.invalidated)
        assertEquals("Bearer token-1", server.takeRequest().getHeader("Authorization"))
        val second = server.takeRequest()
        assertEquals("Bearer token-2", second.getHeader("Authorization"))
        assertNull("OAuth calls must not send the API key", second.requestUrl!!.queryParameter("key"))
        assertEquals("true", second.requestUrl!!.queryParameter("mine"))
    }

    @Test
    fun missingApiKeyFailsWithoutNetwork() = runTest {
        val (r, _) = repo(apiKey = "")
        expectFailure<YouTubeFailure.NotConfigured> { r.channel("UC1") }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun concurrentIdenticalRequestsAreCoalesced() = runTest {
        val hits = AtomicInteger()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                hits.incrementAndGet()
                return MockResponse().setBody(fixture("search_videos.json")).setBodyDelay(200, TimeUnit.MILLISECONDS)
            }
        }
        val (r, _) = repo()
        val results = List(5) { async { r.search("same", SearchType.VIDEO, SafeSearch.MODERATE, null, null) } }.awaitAll()
        assertTrue(results.all { it.items.size == 3 })
        assertEquals(1, hits.get())
    }

    @Test
    fun subscribeSendsDocumentedBody() = runTest {
        server.enqueue(MockResponse().setBody("""{"id":"sub1","snippet":{"title":"Ch","resourceId":{"kind":"youtube#channel","channelId":"UC1"}}}"""))
        val (r, quota) = repo()
        val s = r.subscribe("UC1")
        assertEquals("sub1", s.subscriptionId)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertTrue(req.body.readUtf8().contains("\"channelId\":\"UC1\""))
        assertEquals(50, quota.snapshot().unitsUsed)
    }

    @Test
    fun checkApiKeySendsTheCandidateKeyNotTheActiveOne() = runTest {
        server.enqueue(MockResponse().setBody("""{"items":[]}"""))
        val (r, quota) = repo(apiKey = "active-key")
        r.checkApiKey("AIzaCandidate")
        val req = server.takeRequest()
        assertEquals("AIzaCandidate", req.requestUrl!!.queryParameter("key"))
        assertEquals("/youtube/v3/videoCategories", req.requestUrl!!.encodedPath)
        assertEquals(1, quota.snapshot().unitsUsed)
    }

    @Test
    fun checkApiKeyReportsRejectedKey() = runTest {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"code":400,"message":"API key not valid","errors":[{"reason":"badRequest"}],"status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}"""))
        val (r, _) = repo()
        expectFailure<YouTubeFailure.NotConfigured> { r.checkApiKey("AIzaWrong") }
    }

    @Test
    fun checkApiKeyWithBlankKeyFailsWithoutNetwork() = runTest {
        val (r, _) = repo()
        expectFailure<YouTubeFailure.NotConfigured> { r.checkApiKey("") }
        assertEquals(0, server.requestCount)
    }

    private suspend inline fun <reified F : YouTubeFailure> expectFailure(block: () -> Unit) {
        try {
            block()
            fail("expected ${F::class.simpleName}")
        } catch (e: YouTubeException) {
            assertTrue("got ${e.failure}", e.failure is F)
        }
    }

    private class FakeTokens : AccessTokenProvider {
        private var n = 0
        val invalidated = mutableListOf<String>()
        override suspend fun accessToken(scope: String): String = "token-${if (n == 0) ++n else n}"
        override suspend fun invalidate(token: String) { invalidated += token; n++ }
    }
}
