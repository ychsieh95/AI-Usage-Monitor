package cc.holey.aiusagemonitor.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class Pkce(val verifier: String, val challenge: String, val state: String) {
    companion object {
        private val random = SecureRandom()
        private fun b64(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        private fun randomToken(n: Int) = ByteArray(n).also(random::nextBytes).let(::b64)

        fun challengeFor(verifier: String): String =
            b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

        fun create(): Pkce {
            val verifier = randomToken(32)
            return Pkce(verifier, challengeFor(verifier), randomToken(32))
        }
    }
}
