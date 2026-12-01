package cc.holey.aiusagemonitor.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Minimal one-shot HTTP listener on 127.0.0.1 for the Codex OAuth redirect.
 * The browser on the same phone follows `http://localhost:1455/auth/callback?code=…` back to us.
 */
class LoopbackCallbackServer(private val requestedPort: Int, private val path: String) : Closeable {
    private var socket: ServerSocket? = null

    /** The bound port (differs from the requested one when 0 = "any free port" was asked for). */
    val port: Int get() = socket?.localPort ?: requestedPort

    /** Binds now so a port conflict is reported before the browser opens. */
    fun bind() {
        socket = ServerSocket(requestedPort, 4, InetAddress.getByName("127.0.0.1")).apply { reuseAddress = true }
    }

    /** Waits for the redirect and returns its full URL (e.g. `http://localhost:1455/auth/callback?code=…&state=…`). */
    suspend fun awaitCallback(timeoutMs: Long): String = withTimeout(timeoutMs) {
        val server = socket ?: throw IllegalStateException("bind() first")
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { server.close() } }
            thread(name = "oauth-loopback", isDaemon = true) {
                try {
                    while (true) {
                        val client = server.accept()
                        client.soTimeout = 5000
                        val target = client.getInputStream().bufferedReader().readLine()?.split(' ')?.getOrNull(1)
                        val ok = target != null && target.startsWith(path)
                        val html = if (ok) SUCCESS_HTML else "<h1>Not found</h1>"
                        val bytes = html.toByteArray()
                        client.getOutputStream().use {
                            it.write(("HTTP/1.1 ${if (ok) "200 OK" else "404 Not Found"}\r\n" +
                                "Content-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                            it.write(bytes)
                        }
                        client.close()
                        if (ok) {
                            if (cont.isActive) cont.resume("http://127.0.0.1:${server.localPort}$target")
                            break
                        }
                    }
                } catch (e: SocketException) {
                    if (cont.isActive) cont.resumeWithException(e)
                } catch (e: Exception) {
                    if (cont.isActive) cont.resumeWithException(e)
                } finally {
                    runCatching { server.close() }
                }
            }
        }
    }

    override fun close() { runCatching { socket?.close() } }

    companion object {
        private const val SUCCESS_HTML = "<!doctype html><meta name=viewport content='width=device-width'>" +
            "<body style='font-family:sans-serif;text-align:center;padding:48px'>" +
            "<h2>Signed in</h2><p>You can return to AI Usage Monitor.</p></body>"
    }
}

suspend fun <T> withLoopback(port: Int, path: String, block: suspend (LoopbackCallbackServer) -> T): T =
    withContext(Dispatchers.IO) { LoopbackCallbackServer(port, path).use { it.bind(); block(it) } }
