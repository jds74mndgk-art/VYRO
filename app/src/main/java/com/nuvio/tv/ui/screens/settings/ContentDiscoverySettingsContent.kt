@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.ui.screens.settings

import com.nuvio.tv.ui.screens.setup.VyroSetupDialog
import com.nuvio.tv.ui.screens.setup.VyroSetupViewModel
import androidx.compose.material.icons.filled.QrCode2
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.ExperimentalTvMaterial3Api
import com.nuvio.tv.R

@Composable
internal fun ContentDiscoverySettingsContent(
    onNavigateToAddons: () -> Unit,
    onNavigateToCatalogOrder: () -> Unit,
    onNavigateToCollections: () -> Unit,
    showCatalogOrder: Boolean,
    showCollections: Boolean,
    initialFocusRequester: FocusRequester?
) {
    var showAioStreams by rememberSaveable { mutableStateOf(false) }
    val nuvioImport: NuvioImportViewModel = hiltViewModel()
    var returnFocusRow by rememberSaveable { mutableStateOf(AIOSTREAMS_ROW) }
    val hubAioStreamsRequester = remember { FocusRequester() }
    val aioStreamsPageRequester = remember { FocusRequester() }
    var returningToHub by remember { mutableStateOf(false) }

    BackHandler(enabled = showAioStreams) {
        returnFocusRow = AIOSTREAMS_ROW
        showAioStreams = false
        returningToHub = true
    }

    LaunchedEffect(showAioStreams) {
        val requester = when {
            showAioStreams -> aioStreamsPageRequester
            returningToHub -> hubAioStreamsRequester
            else -> return@LaunchedEffect
        }
        returningToHub = false
        runCatching { requester.requestFocus() }
    }

    NuvioImportDialog(nuvioImport)
    val setup: VyroSetupViewModel = hiltViewModel()
    VyroSetupDialog(setup)

    if (showAioStreams) {
        AioStreamsSettingsContent(initialFocusRequester = aioStreamsPageRequester)
    } else {
        ContentDiscoveryHub(
            onNavigateToAddons = {
                returnFocusRow = ADDONS_ROW
                onNavigateToAddons()
            },
            onNavigateToCatalogOrder = {
                returnFocusRow = CATALOG_ORDER_ROW
                onNavigateToCatalogOrder()
            },
            onNavigateToCollections = {
                returnFocusRow = COLLECTIONS_ROW
                onNavigateToCollections()
            },
            onNavigateToAioStreams = {
                returnFocusRow = AIOSTREAMS_ROW
                showAioStreams = true
            },
            onImportFromNuvio = nuvioImport::showPhoneCode,
            onEnterTmdbKey = setup::showPhoneCode,
            showCatalogOrder = showCatalogOrder,
            showCollections = showCollections,
            initialFocusRequester = initialFocusRequester,
            returnFocusRow = when (returnFocusRow) {
                ADDONS_ROW -> returnFocusRow
                CATALOG_ORDER_ROW -> returnFocusRow.takeIf { showCatalogOrder }
                COLLECTIONS_ROW -> returnFocusRow.takeIf { showCollections }
                else -> null
            } ?: AIOSTREAMS_ROW,
            aioStreamsFocusRequester = hubAioStreamsRequester
        )
    }
}

@Composable
private fun ContentDiscoveryHub(
    onNavigateToAddons: () -> Unit,
    onNavigateToCatalogOrder: () -> Unit,
    onNavigateToCollections: () -> Unit,
    onNavigateToAioStreams: () -> Unit,
    onImportFromNuvio: () -> Unit,
    onEnterTmdbKey: () -> Unit,
    showCatalogOrder: Boolean,
    showCollections: Boolean,
    initialFocusRequester: FocusRequester?,
    returnFocusRow: String,
    aioStreamsFocusRequester: FocusRequester
) {
    fun rowModifier(row: String): Modifier =
        if (initialFocusRequester != null && returnFocusRow == row) {
            Modifier.focusRequester(initialFocusRequester)
        } else {
            Modifier
        }

    val hubScrollState = rememberScrollState()
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(hubScrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsDetailHeader(
                title = stringResource(R.string.settings_content_discovery),
                subtitle = stringResource(R.string.settings_content_discovery_subtitle)
            )
            SettingsGroupCard(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.settings_content_discovery_section_sources)
            ) {
                SettingsActionRow(
                    title = stringResource(R.string.aiostreams_title),
                    subtitle = stringResource(R.string.aiostreams_row_subtitle),
                    onClick = onNavigateToAioStreams,
                    leadingIcon = Icons.Default.Link,
                    modifier = rowModifier(AIOSTREAMS_ROW).focusRequester(aioStreamsFocusRequester)
                )
                SettingsActionRow(
                    title = stringResource(R.string.setup_key_label),
                    subtitle = stringResource(R.string.setup_key_row_subtitle),
                    onClick = onEnterTmdbKey,
                    leadingIcon = Icons.Default.QrCode2
                )
                SettingsActionRow(
                    title = stringResource(R.string.nuvio_import_title),
                    subtitle = stringResource(R.string.nuvio_import_row_subtitle),
                    onClick = onImportFromNuvio,
                    leadingIcon = Icons.Default.FileDownload
                )
                SettingsActionRow(
                    title = stringResource(R.string.addon_title),
                    subtitle = stringResource(R.string.settings_content_discovery_addons_list_subtitle),
                    onClick = onNavigateToAddons,
                    leadingIcon = Icons.Default.Extension,
                    modifier = rowModifier(ADDONS_ROW)
                )
            }
            if (showCatalogOrder || showCollections) {
                SettingsGroupCard(
                    modifier = Modifier.fillMaxWidth(),
                    title = stringResource(R.string.settings_content_discovery_section_home)
                ) {
                    if (showCatalogOrder) {
                        SettingsActionRow(
                            title = stringResource(R.string.addon_reorder_title),
                            subtitle = stringResource(R.string.addon_reorder_subtitle),
                            onClick = onNavigateToCatalogOrder,
                            leadingIcon = Icons.Default.Reorder,
                            modifier = rowModifier(CATALOG_ORDER_ROW)
                        )
                    }
                    if (showCollections) {
                        SettingsActionRow(
                            title = stringResource(R.string.collections_card_title),
                            subtitle = stringResource(R.string.collections_card_subtitle),
                            onClick = onNavigateToCollections,
                            leadingIcon = Icons.Default.FolderOpen,
                            modifier = rowModifier(COLLECTIONS_ROW)
                        )
                    }
                }
            }
        }
        SettingsVerticalScrollIndicators(state = hubScrollState)
    }
}

private const val AIOSTREAMS_ROW = "aiostreams"
private const val ADDONS_ROW = "addons"
private const val CATALOG_ORDER_ROW = "catalog_order"
private const val COLLECTIONS_ROW = "collections"
