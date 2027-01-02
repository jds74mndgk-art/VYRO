package com.nuvio.tv.data.recommend

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
data class TitleRating(val liked: Boolean, val title: String, val atMs: Long)

/** On how many [days] a title was shown, the last of them as an epoch day. */
@Serializable
data class ShownTitle(val days: Int, val lastDay: Long, val opened: Boolean = false)

/** What the engine remembers itself. What was watched stays in the watch history. Keys are [TitleKey]s as text. */
@Serializable
data class TasteMemory(
    val enabled: Boolean = true,
    val clearedAtMs: Long = 0,
    val ratings: Map<String, TitleRating> = emptyMap(),
    val shown: Map<String, ShownTitle> = emptyMap()
)

/** One separate file per profile. Every call names its profile, so a switch can never mix two of them up. */
@Singleton
class TasteStore @Inject constructor(private val factory: ProfileDataStoreFactory) {
    private val key = stringPreferencesKey("taste")
    private val json = Json { ignoreUnknownKeys = true }

    fun observe(profileId: Int): Flow<TasteMemory> =
        factory.get(profileId, FEATURE).data.map(::decode).distinctUntilChanged()

    suspend fun update(profileId: Int, change: (TasteMemory) -> TasteMemory) {
        factory.get(profileId, FEATURE).edit { prefs ->
            prefs[key] = json.encodeToString(TasteMemory.serializer(), change(decode(prefs)))
        }
    }

    private fun decode(prefs: Preferences): TasteMemory = try {
        prefs[key]?.let { json.decodeFromString(TasteMemory.serializer(), it) }
    } catch (e: SerializationException) {
        null
    } ?: TasteMemory()

    private companion object {
        const val FEATURE = "taste"
    }
}
