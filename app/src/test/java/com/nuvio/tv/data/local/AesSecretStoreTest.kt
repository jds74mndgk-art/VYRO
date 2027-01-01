package com.nuvio.tv.data.local

import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AesSecretStoreTest {
    private fun store(seed: Byte) = AesSecretStore { SecretKeySpec(ByteArray(32) { seed }, "AES") }
    private val url = "https://aio.example.com/stremio/uuid/config"

    @Test
    fun `round trip hides the value`() {
        val stored = store(1).encrypt(url)
        assertFalse("aio.example.com" in stored)
        assertEquals(url, store(1).decrypt(stored))
        assertNotEquals(stored, store(1).encrypt(url))
    }

    @Test
    fun `another key, damaged or plain data gives null`() {
        val stored = store(1).encrypt(url)
        assertNull(store(2).decrypt(stored))
        assertNull(store(1).decrypt(stored.dropLast(8)))
        assertNull(store(1).decrypt("enc1:%%%"))
        assertNull(store(1).decrypt(url))
    }
}
