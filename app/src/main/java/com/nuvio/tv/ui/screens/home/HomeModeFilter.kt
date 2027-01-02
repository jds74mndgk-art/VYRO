package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.data.home.HomeMode
import com.nuvio.tv.domain.model.isSeriesLikeType

internal fun List<ContinueWatchingItem>.forHomeMode(mode: HomeMode?): List<ContinueWatchingItem> {
    if (mode == null || mode == HomeMode.ALL) return this
    return filter { item ->
        val isSeries = when (item) {
            is ContinueWatchingItem.InProgress -> isSeriesLikeType(item.progress.contentType)
            is ContinueWatchingItem.NextUp -> true
        }
        isSeries == (mode == HomeMode.SERIES)
    }
}
