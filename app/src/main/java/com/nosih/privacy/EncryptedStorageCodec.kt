package com.nosih.privacy

import android.content.Context
import com.nosih.security.KeystoreSecretBox
import com.nosih.security.SecretBox
import java.security.SecureRandom
import java.util.Base64

/**
 * Hardware-backed Encryption-at-Rest codec for NOSIH personal intelligence tables
 * (`kg_nodes.summary`, `user_profile.encrypted_value`, and optional SQLCipher DB passphrase).
 *
 * Uses AndroidKeyStore AES-256-GCM ([KeystoreSecretBox]) with an `"enc:"` envelope prefix so
 * legacy plaintext rows upgrade seamlessly on write while all newly stored KG summaries and
 * profile traits remain unreadable in raw SQLite dumps.
 *
 * Fails closed by default: if AES-256-GCM sealing fails, [encryptField] throws
 * [IllegalStateException] rather than silently persisting sensitive plaintext.
 */
class EncryptedStorageCodec(
    private val secretBox: SecretBox = KeystoreSecretBox(alias = "nosih_vault_aes256"),
    private val allowPlaintextFallback: Boolean = false,
) {
    private val dbKeyLock = Any()

    fun encryptField(plain: String): String {
        if (plain.isEmpty()) return ""
        val sealedResult = runCatching { secretBox.seal(plain) }
        val sealed = sealedResult.getOrNull()
        if (!sealed.isNullOrEmpty()) {
            return PREFIX + sealed
        }
        if (allowPlaintextFallback) {
            return plain
        }
        throw IllegalStateException(
            "NOSIH AES-256-GCM encryption failed; refusing to persist unencrypted data",
            sealedResult.exceptionOrNull(),
        )
    }

    /**
     * Decrypts a stored field value, returning `null` when an encrypted `"enc:"` payload fails to
     * open (e.g. transient AndroidKeyStore failure or corrupted ciphertext) so callers can
     * explicitly distinguish decryption failure (`null`) from a legitimately empty string (`""`).
     */
    fun decryptFieldOrNull(stored: String): String? {
        if (stored.isEmpty()) return ""
        if (!isEncrypted(stored)) return stored
        val payload = stored.removePrefix(PREFIX)
        if (payload.isEmpty()) return ""
        return runCatching { secretBox.open(payload) }.getOrNull()
    }

    fun decryptField(stored: String): String = decryptFieldOrNull(stored) ?: ""

    fun isEncrypted(stored: String): Boolean =
        stored.startsWith(PREFIX) && stored.length > PREFIX.length

    /**
     * Derives or retrieves a 256-bit random passphrase wrapped by AndroidKeyStore AES-256-GCM,
     * ready to unlock an encrypted SQLCipher database handle without ever storing raw key bytes.
     * Thread-safe and uses synchronous commit so the wrapped key is durable before DB creation.
     */
    fun getOrCreateDbPassphrase(context: Context): ByteArray = synchronized(dbKeyLock) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_WRAPPED_DB_SECRET, null)
        if (!existing.isNullOrEmpty()) {
            val decoded = runCatching {
                val opened = secretBox.open(existing) ?: return@runCatching null
                Base64.getDecoder().decode(opened)
            }.getOrNull()
            if (decoded != null && decoded.size == KEY_BYTES) {
                return@synchronized decoded
            }
            throw IllegalStateException(
                "Failed to unwrap existing NOSIH database passphrase from AndroidKeyStore; refusing to overwrite existing vault key",
            )
        }

        val rawKey = ByteArray(KEY_BYTES).also { SecureRandom().nextBytes(it) }
        val encoded = Base64.getEncoder().encodeToString(rawKey)
        val wrapped = secretBox.seal(encoded)
        check(wrapped.isNotEmpty()) { "Failed to seal NOSIH database passphrase via AndroidKeyStore" }
        prefs.edit().putString(KEY_WRAPPED_DB_SECRET, wrapped).commit()
        rawKey
    }

    companion object {
        private const val PREFIX = "enc:"
        private const val PREFS_NAME = "nosih_vault_meta"
        private const val KEY_WRAPPED_DB_SECRET = "wrapped_db_passphrase_v1"
        private const val KEY_BYTES = 32
    }
}
