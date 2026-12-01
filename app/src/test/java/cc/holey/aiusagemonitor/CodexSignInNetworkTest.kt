package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.auth.CodexOAuth
import cc.holey.aiusagemonitor.auth.Pkce
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class CodexSignInNetworkTest {
    @Test fun deviceSignInRecoversFromDnsFailureAtEveryStage() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"device_auth_id":"fictional-device","user_code":"TEST-1234","interval":"5"}"""))
            server.enqueue(MockResponse().setResponseCode(403))
            server.enqueue(MockResponse().setBody("""{"authorization_code":"fictional-code","code_verifier":"fictional-verifier"}"""))
            server.enqueue(MockResponse().setBody("""{"access_token":"fictional-access","refresh_token":"fictional-refresh"}"""))
            val attempts = mutableMapOf<String, Int>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val path = chain.request().url.encodedPath
                val attempt = (attempts[path] ?: 0) + 1
                attempts[path] = attempt
                if (attempt == 1) throw UnknownHostException("fictional DNS failure")
                chain.proceed(chain.request())
            }.build()
            val oauth = CodexOAuth(client, issuer = server.url("/").toString().trimEnd('/'))

            val code = oauth.requestDeviceCode()
            val tokens = oauth.completeDeviceCode(code) { }

            assertEquals("fictional-access", tokens.accessToken)
            assertEquals("fictional-refresh", tokens.refreshToken)
            assertEquals(2, attempts["/api/accounts/deviceauth/usercode"])
            assertEquals(3, attempts["/api/accounts/deviceauth/token"])
            assertEquals(2, attempts["/oauth/token"])
            assertEquals(4, server.requestCount)
        }
    }

    @Test fun browserExchangeRecoversFromDnsFailure() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"access_token":"fictional-access"}"""))
            var attempts = 0
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                if (++attempts == 1) throw UnknownHostException("fictional DNS failure")
                chain.proceed(chain.request())
            }.build()
            val oauth = CodexOAuth(client, issuer = server.url("/").toString().trimEnd('/'))

            assertEquals("fictional-access", oauth.exchange("fictional-code", Pkce.create()).accessToken)
            assertEquals(2, attempts)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun persistentDnsFailureStopsAfterThreeAttempts() = runTest {
        var attempts = 0
        val client = OkHttpClient.Builder().addInterceptor {
            attempts++
            throw UnknownHostException("fictional DNS failure")
        }.build()

        try {
            CodexOAuth(client).requestDeviceCode()
            fail("Expected DNS failure")
        } catch (_: UnknownHostException) {
            assertEquals(3, attempts)
        }
    }

    @Test fun exchangeDoesNotReplayCodeAfterOtherNetworkFailures() = runTest {
        var attempts = 0
        val client = OkHttpClient.Builder().addInterceptor {
            attempts++
            throw IOException("fictional connection reset after sending request")
        }.build()

        try {
            CodexOAuth(client).exchange("fictional-code", Pkce.create())
            fail("Expected connection failure")
        } catch (_: IOException) {
            assertEquals(1, attempts)
        }
    }
}
