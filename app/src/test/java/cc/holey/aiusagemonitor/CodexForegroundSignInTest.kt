package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.auth.CodexOAuth
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test
import java.net.UnknownHostException

class CodexForegroundSignInTest {
    private val code = CodexOAuth.DeviceCode(
        "https://auth.openai.com/codex/device", "TEST-1234", "fictional-device", 5,
    )

    @Test fun inFlightDnsFailureWaitsForForegroundBeforeRetrying() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"authorization_code":"fictional-code","code_verifier":"fictional-verifier"}"""))
            server.enqueue(MockResponse().setBody("""{"access_token":"fictional-access"}"""))
            val waitingForForeground = CompletableDeferred<Unit>()
            val foreground = CompletableDeferred<Unit>()
            var attempts = 0
            var readinessChecks = 0
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                if (++attempts == 1) throw UnknownHostException("fictional background network denial")
                chain.proceed(chain.request())
            }.build()
            val oauth = CodexOAuth(
                client,
                clock = { testScheduler.currentTime },
                issuer = server.url("/").toString().trimEnd('/'),
                awaitSignInReady = {
                    if (++readinessChecks > 1) {
                        waitingForForeground.complete(Unit)
                        foreground.await()
                    }
                },
            )
            val signIn = async { oauth.completeDeviceCode(code) }
            waitingForForeground.await()
            delay(30_000)
            assertFalse(signIn.isCompleted)
            assertEquals(1, attempts)
            assertEquals(0, server.requestCount)

            foreground.complete(Unit)
            assertEquals("fictional-access", signIn.await().accessToken)
            assertEquals(3, readinessChecks)
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun expiredCodeIsNotPolledAfterReturningToForeground() = runTest {
        MockWebServer().use { server ->
            val oauth = CodexOAuth(
                OkHttpClient(),
                clock = { testScheduler.currentTime },
                issuer = server.url("/").toString().trimEnd('/'),
                awaitSignInReady = { delay(CodexOAuth.DEVICE_CODE_TTL_MS) },
            )
            try {
                oauth.completeDeviceCode(code)
                fail("Expected expiry after foreground wait")
            } catch (error: IllegalStateException) {
                assertEquals("The sign-in code expired. Start again.", error.message)
                assertEquals(0, server.requestCount)
            }
        }
    }

    @Test fun cancellingWhileBackgroundedDoesNotSendARequest() = runTest {
        MockWebServer().use { server ->
            val waiting = CompletableDeferred<Unit>()
            val foreground = CompletableDeferred<Unit>()
            val oauth = CodexOAuth(
                OkHttpClient(),
                issuer = server.url("/").toString().trimEnd('/'),
                awaitSignInReady = { waiting.complete(Unit); foreground.await() },
            )
            val signIn = async { oauth.completeDeviceCode(code) }
            waiting.await()
            signIn.cancelAndJoin()
            foreground.complete(Unit)
            assertEquals(0, server.requestCount)
        }
    }
}
