package com.nuvio.tv.data.tmdb

import android.content.Context
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.data.local.SecretStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The TMDB key typed in on this TV. A key from local.properties is only the fallback. */
object TmdbKey {
    private val entered = MutableStateFlow("")

    /** Emits when a key is loaded or entered. */
    val changes: StateFlow<String> = entered.asStateFlow()

    val value: String get() = entered.value.ifBlank { BuildConfig.TMDB_API_KEY }

    internal fun set(key: String) {
        entered.value = key
    }
}

/** Keeps the entered key encrypted on the TV. */
@Singleton
class TmdbKeyStore @Inject constructor(
    @ApplicationContext context: Context,
    private val secrets: SecretStore
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    /** Called once when the app starts. */
    fun load() {
        val stored = prefs.getString(KEY, null) ?: return
        TmdbKey.set(secrets.decrypt(stored).orEmpty())
    }

    fun save(key: String) {
        prefs.edit().putString(KEY, secrets.encrypt(key)).apply()
        TmdbKey.set(key)
    }

    private companion object {
        const val PREFS = "vyro_tmdb"
        const val KEY = "api_key"
    }
}
