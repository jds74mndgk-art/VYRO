package com.nuvio.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo

private val PageTop = Color(0xFF2A2A30)
private const val PageFade = 0.45f

/**
 * The background of a page: dark grey that runs into black. The gradient belongs to the window, not
 * to the element, so a page below the top menu continues where the menu left off.
 * Other themes and the black AMOLED setting keep their own plain color.
 */
@Composable
fun Modifier.pageBackground(): Modifier {
    val base = NuvioTheme.colors.Background
    val gradient = base == ThemeColors.Vyro.background
    val windowHeight = LocalWindowInfo.current.containerSize.height.toFloat()
    var top by remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned { top = it.positionInWindow().y }.drawBehind {
        if (gradient && windowHeight > 0f) {
            drawRect(
                Brush.verticalGradient(
                    0f to PageTop,
                    PageFade to base,
                    1f to Color.Black,
                    startY = -top,
                    endY = windowHeight - top
                )
            )
        } else {
            drawRect(base)
        }
    }
}
