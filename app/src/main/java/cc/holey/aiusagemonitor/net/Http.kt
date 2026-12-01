package cc.holey.aiusagemonitor.net

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object Http {
    fun client(context: Context): OkHttpClient = OkHttpClient.Builder()
            .dns(FallbackDns(ActiveNetworkDns(context.applicationContext)))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
}

/** Resolves on Android's current default network so a paused VPN cannot leave stale DNS routing. */
private class ActiveNetworkDns(context: Context) : Dns {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    override fun lookup(hostname: String): List<InetAddress> {
        val network = connectivity.activeNetwork ?: return emptyList()
        return network.getAllByName(hostname).toList()
    }
}

/** Non-2xx response. [body] is truncated and must never contain tokens (we never log request headers). */
class HttpStatusException(val code: Int, val body: String, val retryAfterSec: Long?) :
    IOException("HTTP $code")

data class HttpResult(val code: Int, val body: String, val retryAfterSec: Long?)

suspend fun OkHttpClient.send(request: Request): HttpResult = withContext(Dispatchers.IO) {
    newCall(request).execute().use { r ->
        HttpResult(r.code, r.body?.string().orEmpty(), r.header("Retry-After")?.trim()?.toLongOrNull())
    }
}

fun HttpResult.requireSuccess(): String {
    if (code !in 200..299) throw HttpStatusException(code, body.take(300), retryAfterSec)
    return body
}
