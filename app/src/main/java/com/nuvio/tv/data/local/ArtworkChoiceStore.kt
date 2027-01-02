package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.domain.model.ArtworkChoice
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The images each profile picked by hand, by [com.nuvio.tv.domain.model.artworkKey]. */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class ArtworkChoiceStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    private val choicesKey = stringPreferencesKey("choices")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), ArtworkChoice.serializer())

    val choices: Flow<Map<String, ArtworkChoice>> = profileManager.activeProfileId
        .flatMapLatest { profileId -> factory.get(profileId, FEATURE).data.map { decode(it[choicesKey]) } }
        .distinctUntilChanged()

    /** [keys] are the ids one title is known by. An empty choice removes it. */
    suspend fun set(keys: List<String>, choice: ArtworkChoice) {
        factory.get(profileManager.activeProfileId.value, FEATURE).edit { prefs ->
            val all = decode(prefs[choicesKey]).toMutableMap()
            keys.forEach { if (choice == ArtworkChoice()) all.remove(it) else all[it] = choice }
            prefs[choicesKey] = json.encodeToString(serializer, all)
        }
    }

    private fun decode(stored: String?): Map<String, ArtworkChoice> = try {
        stored?.let { json.decodeFromString(serializer, it) }.orEmpty()
    } catch (e: SerializationException) {
        emptyMap()
    }

    private companion object {
        const val FEATURE = "artwork_choices"
    }
}
