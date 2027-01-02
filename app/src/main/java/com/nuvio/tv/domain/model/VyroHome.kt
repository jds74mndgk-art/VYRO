package com.nuvio.tv.domain.model

/** Id of the built-in source of the homepage rows. */
const val VYRO_HOME_ID = "vyro.home"

fun isVyroHome(addonId: String): Boolean = addonId == VYRO_HOME_ID

private const val COMPARED_ITEMS = 20
private const val MIN_ROW_ITEMS = 6

/**
 * Drops a title from a VYRO row when an earlier VYRO row already shows it near its start.
 * A row that would become too short stays whole.
 */
fun withoutRepeatedTitles(rows: List<CatalogRow>): List<CatalogRow> {
    val seen = HashSet<String>()
    return rows.map { row ->
        if (!isVyroHome(row.addonId)) return@map row
        val fresh = row.items.filter { "${it.apiType}:${it.id}" !in seen }
        val shown = if (fresh.size == row.items.size || fresh.size < MIN_ROW_ITEMS) row else row.copy(items = fresh)
        shown.items.take(COMPARED_ITEMS).mapTo(seen) { "${it.apiType}:${it.id}" }
        shown
    }
}
