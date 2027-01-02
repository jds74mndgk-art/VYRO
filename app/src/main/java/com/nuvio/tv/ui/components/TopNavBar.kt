package com.nuvio.tv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.R
import com.nuvio.tv.ui.theme.NuvioTheme

/** One entry of the top bar. With an [icon] the label is only read aloud. */
class TopNavEntry(
    val label: String,
    val selected: Boolean,
    val requester: FocusRequester,
    val icon: ImageVector? = null,
    val onClick: () -> Unit
)

fun topNavIcon(route: String): ImageVector? = when (route) {
    "search" -> Icons.Default.Search
    "settings" -> Icons.Default.Settings
    else -> null
}

/** The menu on top of the root screens: profile left, the pages centered, the logo right. */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun TopNavBar(
    entries: List<TopNavEntry>,
    modifier: Modifier = Modifier,
    profile: (@Composable () -> Unit)? = null
) {
    val selected = entries.firstOrNull { it.selected } ?: entries.firstOrNull() ?: return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = NuvioTheme.spacing.xxxl)
    ) {
        Box(modifier = Modifier.align(Alignment.CenterStart)) { profile?.invoke() }
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                // Coming up from the page lands on the page that is open.
                .focusRestorer(selected.requester)
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            entries.forEach { entry -> TopNavItem(entry) }
        }
        Image(
            painter = painterResource(R.drawable.vyro_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.align(Alignment.CenterEnd).size(28.dp)
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TopNavItem(entry: TopNavEntry) {
    val shape = RoundedCornerShape(percent = 50)
    val on = entry.selected
    val content = if (on) NuvioTheme.colors.Background else NuvioTheme.colors.TextPrimary
    Card(
        onClick = entry.onClick,
        modifier = Modifier.focusRequester(entry.requester),
        shape = CardDefaults.shape(shape = shape),
        colors = CardDefaults.colors(
            containerColor = if (on) NuvioTheme.colors.TextPrimary else Color.Transparent,
            focusedContainerColor = if (on) NuvioTheme.colors.TextPrimary else Color.White.copy(alpha = 0.16f)
        ),
        border = CardDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, NuvioTheme.palette.accentGradient.last()),
                shape = shape
            )
        ),
        scale = CardDefaults.scale(focusedScale = 1.06f)
    ) {
        Box(
            modifier = Modifier.height(36.dp).padding(horizontal = NuvioTheme.spacing.lg),
            contentAlignment = Alignment.Center
        ) {
            if (entry.icon != null) {
                Icon(entry.icon, contentDescription = entry.label, tint = content, modifier = Modifier.size(20.dp))
            } else {
                Text(
                    text = entry.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = content
                )
            }
        }
    }
}
