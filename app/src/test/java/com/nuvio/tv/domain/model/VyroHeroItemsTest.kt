package com.nuvio.tv.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class VyroHeroItemsTest {
    @Test
    fun `takes the first ten trending titles with artwork in order`() {
        val items = (1..14).map { item("$it", background = if (it == 2) null else "art") }
        val rows = listOf(row("top_picks", listOf(item("99"))), row("trending_nl", items))

        assertEquals(listOf("1") + (3..11).map { "$it" }, vyroHeroItems(rows).map { it.id })
    }

    @Test
    fun `is empty without the trending row`() {
        assertEquals(emptyList<MetaPreview>(), vyroHeroItems(listOf(row("popular", listOf(item("1"))))))
    }

    private fun row(id: String, items: List<MetaPreview>) = CatalogRow(
        addonId = VYRO_HOME_ID,
        addonName = "VYRO",
        addonBaseUrl = "",
        catalogId = id,
        catalogName = id,
        type = ContentType.MOVIE,
        items = items
    )

    private fun item(id: String, background: String? = "art") = MetaPreview(
        id = id,
        type = ContentType.MOVIE,
        name = id,
        poster = null,
        posterShape = PosterShape.POSTER,
        background = background,
        logo = null,
        description = null,
        releaseInfo = null,
        imdbRating = null,
        genres = emptyList()
    )
}
