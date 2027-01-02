package com.nuvio.tv.data.tmdb

import com.nuvio.tv.core.logging.Log
import com.nuvio.tv.data.local.database.CachedMetadata
import com.nuvio.tv.data.local.database.MetadataCacheDao
import com.nuvio.tv.domain.repository.DetailResult
import com.squareup.moshi.JsonDataException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import retrofit2.Response

/** Keeps TMDB answers in the database. An answer that is too old to be fresh still covers a short outage. */
internal class TmdbCache(
    private val dao: MetadataCacheDao,
    private val nowMs: () -> Long
) {
    @Volatile
    private var lastCleanupMs = 0L

    /** [decode] returns null for a stored answer it can no longer read. */
    suspend fun <B, T> load(
        key: String,
        freshMs: Long,
        encode: (T) -> String,
        decode: (String) -> T?,
        request: suspend () -> Response<B>,
        convert: (B) -> T
    ): DetailResult<T> {
        val cached = dao.get(key)?.takeIf { nowMs() - it.fetchedAtMs in 0 until KEEP_MS }
        if (cached != null && nowMs() - cached.fetchedAtMs < freshMs) {
            decode(cached.json)?.let { return DetailResult.Success(it) }
        }

        val failure = try {
            val response = request()
            val body = response.body()
            if (response.isSuccessful && body != null) {
                val value = convert(body)
                dao.put(CachedMetadata(key, encode(value), nowMs()))
                cleanUp()
                return DetailResult.Success(value)
            }
            when (response.code()) {
                401 -> return DetailResult.InvalidKey
                404 -> return DetailResult.NotFound
                else -> DetailResult.Unavailable
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Request $key failed: ${e.javaClass.simpleName}")
            DetailResult.Unavailable
        } catch (e: JsonDataException) {
            Log.w(TAG, "Unexpected answer for $key", e)
            DetailResult.Unavailable
        }
        return cached?.let { decode(it.json) }?.let { DetailResult.Success(it, isStale = true) } ?: failure
    }

    private suspend fun cleanUp() {
        if (nowMs() - lastCleanupMs < TimeUnit.DAYS.toMillis(1)) return
        lastCleanupMs = nowMs()
        dao.deleteFetchedBefore(nowMs() - KEEP_MS)
    }

    private companion object {
        const val TAG = "TmdbCache"
        val KEEP_MS = TimeUnit.DAYS.toMillis(30)
    }
}
