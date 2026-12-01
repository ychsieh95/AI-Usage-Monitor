package cc.holey.aiusagemonitor

import cc.holey.aiusagemonitor.net.FallbackDns
import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class FallbackDnsTest {
    private fun dns(lookup: (String) -> List<InetAddress>): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = lookup.invoke(hostname)
    }

    private val addresses = listOf(InetAddress.getByAddress(byteArrayOf(192.toByte(), 0, 2, 1)))

    @Test fun usesSystemResolverWhenNetworkLookupThrows() {
        val requestedHosts = mutableListOf<String>()
        val dns = FallbackDns(
            primary = dns { throw UnknownHostException("fictional network lookup failure") },
            fallback = dns { hostname -> requestedHosts += hostname; addresses },
        )

        assertEquals(addresses, dns.lookup("auth.openai.com"))
        assertEquals(listOf("auth.openai.com"), requestedHosts)
    }

    @Test fun usesSystemResolverWhenNetworkIsUnavailable() {
        val dns = FallbackDns(dns { emptyList() }, dns { addresses })
        assertEquals(addresses, dns.lookup("auth.openai.com"))
    }

    @Test fun successfulNetworkLookupDoesNotCallFallback() {
        val dns = FallbackDns(dns { addresses }, dns { error("Unexpected fallback") })
        assertEquals(addresses, dns.lookup("auth.openai.com"))
    }

    @Test fun persistentLookupFailureIsReported() {
        val failure = UnknownHostException("fictional system lookup failure")
        val dns = FallbackDns(
            dns { throw UnknownHostException("fictional network lookup failure") },
            dns { throw failure },
        )
        try {
            dns.lookup("auth.openai.com")
            fail("Expected DNS failure")
        } catch (error: UnknownHostException) {
            assertSame(failure, error)
        }
    }
}
