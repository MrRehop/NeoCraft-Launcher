package org.neocraft.neomod.android

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * App-installation-local authenticator for canonical NeoMod activation descriptor bytes.
 *
 * Key creation is deliberately explicit: authenticate() never creates or replaces a missing key.
 * Losing the Keystore key therefore fails closed and requires rebuilding the snapshot.
 */
class AndroidActivationDescriptorAuthenticator(
    private val alias: String = DEFAULT_ALIAS,
) {
    init {
        require(alias.matches(Regex("^[A-Za-z0-9._-]{1,80}$"))) { "Invalid Keystore alias" }
    }

    /** Creates the HMAC key once. Existing aliases are never silently rotated. */
    @Synchronized
    fun createKey(): Unit {
        val store = loadKeyStore()
        check(!store.containsAlias(alias)) { "Activation descriptor key already exists" }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
            ANDROID_KEYSTORE,
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
            )
                .setKeySize(256)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build(),
        )
        generator.generateKey()
    }

    /** Returns an HMAC tag for the supplied canonical descriptor bytes. */
    @Synchronized
    fun authenticate(canonicalDescriptor: ByteArray): ByteArray {
        require(canonicalDescriptor.isNotEmpty()) { "Descriptor bytes cannot be empty" }
        val key = requireExistingKey()
        return newMac(key).doFinal(canonicalDescriptor)
    }

    /** Verifies a tag without creating a replacement key on failure. */
    @Synchronized
    fun verify(canonicalDescriptor: ByteArray, tag: ByteArray): Boolean {
        if (canonicalDescriptor.isEmpty() || tag.size != TAG_SIZE_BYTES) return false
        val expected = authenticate(canonicalDescriptor)
        return MessageDigest.isEqual(expected, tag)
    }

    /** Explicit destructive operation; callers must rebuild descriptors after key deletion. */
    @Synchronized
    fun deleteKey() {
        loadKeyStore().deleteEntry(alias)
    }

    @Synchronized
    fun hasKey(): Boolean = loadKeyStore().containsAlias(alias)

    private fun requireExistingKey(): SecretKey {
        val entry = loadKeyStore().getEntry(alias, null) as? KeyStore.SecretKeyEntry
            ?: throw IllegalStateException("Activation descriptor Keystore key is missing; rebuild required")
        return entry.secretKey
    }

    private fun newMac(key: SecretKey): Mac =
        Mac.getInstance(HMAC_ALGORITHM).apply { init(key) }

    private fun loadKeyStore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    companion object {
        const val DEFAULT_ALIAS = "neocraft.activation-descriptor.hmac.v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val TAG_SIZE_BYTES = 32
    }
}
