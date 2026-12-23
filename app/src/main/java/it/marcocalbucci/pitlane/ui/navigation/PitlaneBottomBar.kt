package it.marcocalbucci.pitlane.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.hapticClickable
import it.marcocalbucci.pitlane.ui.components.pressScale
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme

/**
 * Bottom bar with the 5 sections, in the style of the template: the selected item gets a soft coral
 * pill and a coral line on top that slides (spring) from the old item to the new one; its icon makes
 * a small pop. Every item shrinks a little while pressed and vibrates lightly. [selectedIndex] is the
 * index in [TopLevelDestination.entries] (-1 = none).
 */
@Composable
fun PitlaneBottomBar(
    selectedIndex: Int,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val destinations = TopLevelDestination.entries
    val colors = MaterialTheme.colorScheme
    val reduced = PitlaneTheme.reducedMotion
    Column(
        modifier = modifier
            .background(colors.surfaceContainerLowest.copy(alpha = 0.97f))
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        HorizontalDivider(color = colors.outlineVariant)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        ) {
            val itemWidthPx = constraints.maxWidth / destinations.size.toFloat()
            val indicatorWidthPx = with(LocalDensity.current) { INDICATOR_WIDTH.toPx() }
            val targetX = itemWidthPx * selectedIndex.coerceAtLeast(0) + (itemWidthPx - indicatorWidthPx) / 2f
            val indicatorX by animateFloatAsState(
                targetValue = targetX,
                animationSpec = if (reduced) {
                    tween(durationMillis = PitlaneMotion.duration(PitlaneMotion.PRESS_MS, true))
                } else {
                    spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
                },
                label = "tabIndicator",
            )
            if (selectedIndex >= 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer { translationX = indicatorX }
                        .width(INDICATOR_WIDTH)
                        .height(2.dp)
                        .clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))
                        .background(colors.primary),
                ) {}
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                destinations.forEachIndexed { index, destination ->
                    BarItem(
                        destination = destination,
                        selected = index == selectedIndex,
                        onClick = { onSelect(destination) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

private val INDICATOR_WIDTH = 24.dp

@Composable
private fun BarItem(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val reduced = PitlaneTheme.reducedMotion
    val source = remember { MutableInteractionSource() }
    val label = stringResource(destination.labelRes)
    val colorSpec = tween<androidx.compose.ui.graphics.Color>(PitlaneMotion.duration(150, reduced))
    val tint by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "tabTint",
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(PitlaneMotion.duration(150, reduced)),
        label = "tabPill",
    )
    // Small pop of the icon when the item becomes selected (not on the first draw).
    val pop = remember { Animatable(1f) }
    var firstDraw by remember { mutableStateOf(true) }
    LaunchedEffect(selected) {
        if (firstDraw) {
            firstDraw = false
        } else if (selected && !reduced) {
            pop.animateTo(1.14f, tween(100))
            pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
        }
    }
    val pillColor = colors.secondaryContainer
    val isSelected = selected
    Column(
        modifier = modifier
            .heightIn(min = 64.dp)
            .pressScale(source)
            .clip(RoundedCornerShape(12.dp))
            .drawBehind {
                drawRoundRect(
                    color = pillColor,
                    alpha = pillAlpha,
                    cornerRadius = CornerRadius(12.dp.toPx()),
                )
            }
            .semantics { this.selected = isSelected }
            .hapticClickable(source, onClick, role = Role.Tab)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(
            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
