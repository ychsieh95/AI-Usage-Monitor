package cc.holey.aiusagemonitor.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class TokenOrigin {
    /** Obtained through this app's own OAuth sign-in — an independent session. */
    SIGN_IN,
    /** Copied from a desktop CLI credentials file — shares (and may rotate) the desktop session. */
    IMPORTED,
}

data class OAuthTokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtEpochMs: Long?,
    val scopes: List<String> = emptyList(),
    val accountId: String? = null,
    val email: String? = null,
    val planType: String? = null,
    val origin: TokenOrigin = TokenOrigin.SIGN_IN,
) {
    fun expiresWithin(nowMs: Long, marginMs: Long): Boolean =
        expiresAtEpochMs != null && expiresAtEpochMs - marginMs <= nowMs

    fun toJson(): String = buildJsonObject {
        put("access_token", accessToken)
        refreshToken?.let { put("refresh_token", it) }
        expiresAtEpochMs?.let { put("expires_at_ms", it) }
        put("scopes", JsonArray(scopes.map(::JsonPrimitive)))
        accountId?.let { put("account_id", it) }
        email?.let { put("email", it) }
        planType?.let { put("plan_type", it) }
        put("origin", origin.name)
    }.toString()

    override fun toString(): String = "OAuthTokens(origin=$origin, expiresAt=$expiresAtEpochMs, account=$accountId)"

    companion object {
        fun fromJson(text: String): OAuthTokens {
            val o = Json.parseToJsonElement(text) as JsonObject
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
            return OAuthTokens(
                accessToken = s("access_token")!!,
                refreshToken = s("refresh_token"),
                expiresAtEpochMs = (o["expires_at_ms"] as? JsonPrimitive)?.longOrNull,
                scopes = (o["scopes"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty(),
                accountId = s("account_id"),
                email = s("email"),
                planType = s("plan_type"),
                origin = s("origin")?.let { runCatching { TokenOrigin.valueOf(it) }.getOrNull() } ?: TokenOrigin.SIGN_IN,
            )
        }
    }
}

/** The refresh token itself was rejected; only a fresh sign-in recovers. */
class ReauthRequiredException(message: String) : Exception(message)
