package com.nuvio.tv.domain.model

private val leadingThemes = listOf(AppTheme.CUSTOM, AppTheme.VYRO, AppTheme.WHITE)

val availableAppThemes: List<AppTheme> = leadingThemes + AppTheme.entries.filterNot { it in leadingThemes }
