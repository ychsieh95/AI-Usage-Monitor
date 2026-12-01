package cc.holey.aiusagemonitor.net

import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException

/** Falls back to Android's system resolver when network-specific resolution is unavailable. */
internal class FallbackDns(
    private val primary: Dns,
    private val fallback: Dns = Dns.SYSTEM,
) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val addresses = try {
            primary.lookup(hostname)
        } catch (_: UnknownHostException) {
            emptyList()
        }
        return addresses.ifEmpty { fallback.lookup(hostname) }
    }
}
