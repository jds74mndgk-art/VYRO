package com.nuvio.tv.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.nuvio.tv.core.logging.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.security.ProviderException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.io.encoding.Base64

/** Encrypts small private values, such as the AIOStreams URL, before they are written to disk. */
interface SecretStore {
    fun encrypt(value: String): String

    /** Null when [stored] is not readable with the key of this device. */
    fun decrypt(stored: String): String?
}

/** AES-GCM with [key]. Values look like `enc1:<base64 of iv and ciphertext>`. */
open class AesSecretStore(private val key: () -> SecretKey) : SecretStore {
    override fun encrypt(value: String): String =
        PREFIX + Base64.encode(seal(key(), value.toByteArray()))

    override fun decrypt(stored: String): String? {
        if (!stored.startsWith(PREFIX)) return null
        return try {
            String(open(key(), Base64.decode(stored.substring(PREFIX.length))))
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: ProviderException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    companion object {
        private const val PREFIX = "enc1:"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
        private const val IV_BYTES = 12

        fun seal(key: SecretKey, plain: ByteArray): ByteArray {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            return cipher.iv + cipher.doFinal(plain)
        }

        fun open(key: SecretKey, sealed: ByteArray): ByteArray {
            require(sealed.size > IV_BYTES)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
            return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
        }
    }
}

/**
 * The data key is wrapped by an Android Keystore key, which cannot leave the device. Only the unwrap goes
 * through the Keystore, so large values stay fast.
 */
@Singleton
class AndroidSecretStore @Inject constructor(
    @ApplicationContext private val context: Context
) : SecretStore {
    private val dataKey by lazy { loadOrCreateDataKey() }
    private val store = AesSecretStore { dataKey }

    override fun encrypt(value: String): String = store.encrypt(value)
    override fun decrypt(stored: String): String? = store.decrypt(stored)

    private fun loadOrCreateDataKey(): SecretKey {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(WRAPPED_KEY, null)
        val keystoreKey = keystoreKey()
        if (wrapped != null) {
            try {
                return SecretKeySpec(AesSecretStore.open(keystoreKey, Base64.decode(wrapped)), "AES")
            } catch (e: BadPaddingException) {
                // The Keystore key was replaced, for example after a reset of the secure storage. Old values are lost.
                Log.w(TAG, "Stored data key is unreadable, creating a new one", e)
            } catch (e: IllegalBlockSizeException) {
                Log.w(TAG, "Stored data key is unreadable, creating a new one", e)
            }
        }
        val raw = ByteArray(32).also(SecureRandom()::nextBytes)
        val sealed = Base64.encode(AesSecretStore.seal(keystoreKey, raw))
        check(prefs.edit().putString(WRAPPED_KEY, sealed).commit()) { "Could not save the data key" }
        return SecretKeySpec(raw, "AES")
    }

    private fun keystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val TAG = "SecretStore"
        const val PREFS = "vyro_secret_store"
        const val WRAPPED_KEY = "data_key"
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "app.vyro.tv.secrets.v1"
    }
}
