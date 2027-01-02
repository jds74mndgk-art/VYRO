package com.nuvio.tv.core.player

import android.content.Context
import android.content.SharedPreferences
import com.nuvio.tv.domain.model.Stream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Remembers sources that failed to start or took long to show a picture, so automatic source
 * selection takes another one while there is one. A source is kept for a day.
 */
object SlowSources {
    /** A first picture later than this counts as slow. */
    const val SLOW_START_SECONDS = 30
    private const val TTL_MS = 24 * 60 * 60 * 1_000L
    private const val PREFS = "vyro_slow_sources"

    private val marked = ConcurrentHashMap<String, Long>()
    @Volatile private var prefs: SharedPreferences? = null

    fun attach(context: Context) {
        val stored = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = stored
        val now = System.currentTimeMillis()
        val edit = stored.edit()
        stored.all.forEach { (key, value) ->
            val at = value as? Long
            if (at != null && now - at < TTL_MS) marked[key] = at else edit.remove(key)
        }
        edit.apply()
    }

    fun mark(
        filename: String?,
        infoHash: String?,
        fileIdx: Int?,
        url: String?,
        now: Long = System.currentTimeMillis()
    ) {
        val keys = keys(filename, infoHash, fileIdx, url)
        keys.forEach { marked[it] = now }
        prefs?.edit()?.apply { keys.forEach { putLong(it, now) } }?.apply()
    }

    fun isSlow(stream: Stream, now: Long = System.currentTimeMillis()): Boolean {
        if (marked.isEmpty()) return false
        return keys(
            stream.behaviorHints?.filename,
            stream.getEffectiveInfoHash(),
            stream.getEffectiveFileIdx(),
            stream.getStreamUrl()
        ).any { key -> marked[key]?.let { now - it < TTL_MS } == true }
    }

    internal fun clear() {
        marked.clear()
        prefs?.edit()?.clear()?.apply()
    }

    // Hashed because addon links can carry account tokens.
    private fun keys(filename: String?, infoHash: String?, fileIdx: Int?, url: String?): List<String> =
        listOfNotNull(
            filename?.takeIf { it.isNotBlank() }?.let { "file:$it" },
            infoHash?.takeIf { it.isNotBlank() }?.let { "hash:${it.lowercase()}:${fileIdx ?: -1}" },
            url?.takeIf { it.isNotBlank() }?.let { "url:$it" }
        ).map { value ->
            MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
}
