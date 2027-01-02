package com.nuvio.tv.data.home

import android.content.Context
import androidx.annotation.StringRes
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.R
import com.nuvio.tv.data.tmdb.TmdbMediaType
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.VYRO_HOME_ID
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/** Films and series together, or one of the two. [type] is the catalog type of every row in that mode. */
enum class HomeMode(val type: String, val media: List<TmdbMediaType>) {
    ALL("all", TmdbMediaType.entries),
    MOVIES("movie", listOf(TmdbMediaType.MOVIE)),
    SERIES("series", listOf(TmdbMediaType.TV))
}

/** The mode picked in the top bar. Home follows it. */
object HomeModeState {
    val selected = kotlinx.coroutines.flow.MutableStateFlow(HomeMode.ALL)
}

/** The rows below "Continue watching", in the order of the homepage. */
enum class HomeRowKind(
    val id: String,
    @StringRes val title: Int,
    val hasMorePages: Boolean = true,
    val modes: Set<HomeMode> = HomeMode.entries.toSet(),
    /** One line under the title that says where the row comes from. */
    @StringRes val explanation: Int? = null
) {
    TOP_PICKS("top_picks", R.string.home_row_top_picks, hasMorePages = false, explanation = R.string.home_row_top_picks_why),
    BECAUSE_YOU_WATCHED(
        "because_you_watched",
        R.string.home_row_because,
        hasMorePages = false,
        explanation = R.string.home_row_because_why
    ),
    TRENDING_NETHERLANDS("trending_nl", R.string.home_row_trending_netherlands),
    TRENDING("trending", R.string.home_row_trending),
    HIDDEN_GEMS(
        "hidden_gems",
        R.string.home_row_hidden_gems,
        hasMorePages = false,
        explanation = R.string.home_row_hidden_gems_why
    ),
    POPULAR("popular", R.string.home_row_popular),
    COMING_HOME(
        "coming_home",
        R.string.home_row_coming_home,
        hasMorePages = false,
        modes = setOf(HomeMode.ALL, HomeMode.MOVIES)
    )
}

/** Decides which catalogs fill the homepage. */
fun interface HomeSources {
    fun sourcesFor(installed: List<Addon>, mode: HomeMode): List<Addon>
}

/** The VYRO rows in the shape of an addon, so they use the loading, paging and focus that Home already has. */
fun vyroHome(mode: HomeMode, title: (Int) -> String) = Addon(
    id = VYRO_HOME_ID,
    name = "VYRO",
    version = "1",
    description = null,
    logo = null,
    baseUrl = "",
    catalogs = HomeRowKind.entries.filter { mode in it.modes }.map { row ->
        CatalogDescriptor(
            type = ContentType.fromString(mode.type),
            rawType = mode.type,
            id = row.id,
            name = title(row.title),
            extra = if (row.hasMorePages) listOf(CatalogExtra("skip")) else emptyList(),
            pageSize = HomeCatalogs.PAGE_SIZE
        )
    },
    types = listOf(ContentType.MOVIE, ContentType.SERIES),
    resources = emptyList()
)

@Module
@InstallIn(SingletonComponent::class)
abstract class HomeModule {
    @Binds
    abstract fun bindReleaseNotes(impl: TmdbReleaseNotes): ReleaseNotes

    companion object {
        /** Without a TMDB key the catalogs of the addons stay on the homepage. */
        @Provides
        fun provideHomeSources(@ApplicationContext context: Context) = HomeSources { installed, mode ->
            if (BuildConfig.TMDB_API_KEY.isBlank()) installed else listOf(vyroHome(mode, context::getString))
        }
    }
}
