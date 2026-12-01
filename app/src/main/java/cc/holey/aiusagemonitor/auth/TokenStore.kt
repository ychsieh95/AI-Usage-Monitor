package cc.holey.aiusagemonitor.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import cc.holey.aiusagemonitor.model.Provider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Persists OAuth tokens encrypted with an AES-GCM key held in the Android Keystore. */
interface TokenStore {
    val signedIn: StateFlow<Set<Provider>>
    fun load(provider: Provider): OAuthTokens?
    fun save(provider: Provider, tokens: OAuthTokens)
    fun clear(provider: Provider)
}

class KeystoreTokenStore(context: Context) : TokenStore {
    private val prefs = context.getSharedPreferences("secure_tokens", Context.MODE_PRIVATE)
    private val _signedIn = MutableStateFlow(Provider.entries.filter { prefs.contains(it.name) }.toSet())
    override val signedIn: StateFlow<Set<Provider>> = _signedIn.asStateFlow()
    /** Decrypted copies, so frequent reads (UI ticks, refresh loop) don't hit the Keystore each time. */
    private val cache = mutableMapOf<Provider, OAuthTokens>()

    @Synchronized
    override fun load(provider: Provider): OAuthTokens? {
        cache[provider]?.let { return it }
        val blob = prefs.getString(provider.name, null) ?: return null
        return runCatching {
            val raw = Base64.decode(blob, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, IV_LEN))
            OAuthTokens.fromJson(String(cipher.doFinal(raw, IV_LEN, raw.size - IV_LEN), Charsets.UTF_8))
                .also { cache[provider] = it }
        }.getOrElse {
            // Key invalidated (e.g. restored onto a new device): treat as signed out.
            clear(provider); null
        }
    }

    @Synchronized
    override fun save(provider: Provider, tokens: OAuthTokens) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val enc = cipher.doFinal(tokens.toJson().toByteArray(Charsets.UTF_8))
        prefs.edit().putString(provider.name, Base64.encodeToString(cipher.iv + enc, Base64.NO_WRAP)).commit()
        cache[provider] = tokens
        _signedIn.value = _signedIn.value + provider
    }

    @Synchronized
    override fun clear(provider: Provider) {
        prefs.edit().remove(provider.name).commit()
        cache.remove(provider)
        _signedIn.value = _signedIn.value - provider
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    private companion object {
        const val ALIAS = "ai_usage_monitor_tokens"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_LEN = 12
    }
}
