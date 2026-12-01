package cc.holey.aiusagemonitor.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.Base64

/** Reads (does not verify) JWT claims — used only for expiry and account metadata of our own tokens. */
object Jwt {
    fun claims(token: String?): JsonObject? = runCatching {
        val payload = token!!.split('.')[1]
        val padded = payload + "=".repeat((4 - payload.length % 4) % 4)
        Json.parseToJsonElement(String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8)) as JsonObject
    }.getOrNull()
}
