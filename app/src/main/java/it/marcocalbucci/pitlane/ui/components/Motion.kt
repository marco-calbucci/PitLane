package it.marcocalbucci.pitlane.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import kotlinx.coroutines.delay

/**
 * Timing and size of the micro-interactions (skill android-ui-motion, sections 5, 6 and 13).
 * With reduced motion the movements shrink to 30% and the durations halve; state always changes.
 */
internal object PitlaneMotion {
    /** Press feedback of buttons and icons: 120 ms. */
    const val PRESS_MS = 120

    /** Entrance of a block and fill of a progress bar: inside the 250-350 ms of the skill. */
    const val ENTER_MS = 300
    const val PROGRESS_MS = 350
    const val STAGGER_MS = 60L

    /** Click feedback of the skill: the element shrinks to 0.96 and comes back. */
    const val BUTTON_PRESSED_SCALE = 0.96f

    /** Wide surfaces (cards, rows) squeeze less, as in the template. */
    const val CARD_PRESSED_SCALE = 0.975f

    private const val REDUCED_AMPLITUDE = 0.3f

    fun amplitude(reduced: Boolean): Float = if (reduced) REDUCED_AMPLITUDE else 1f

    fun duration(ms: Int, reduced: Boolean): Int = if (reduced) ms / 2 else ms
}

/** 0 when [source] is idle, 1 while it is pressed, with a spring (damping ratio 0.8) between the two. */
@Composable
internal fun animatedPress(source: InteractionSource): State<Float> {
    val pressed by source.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
        label = "pressProgress",
    )
}

/** Micro-scale while [source] is pressed (0.96 -> 1 in 120 ms). Uses graphicsLayer: no recomposition. */
@Composable
internal fun Modifier.pressScale(
    source: InteractionSource,
    pressedScale: Float = PitlaneMotion.BUTTON_PRESSED_SCALE,
): Modifier {
    val reduced = PitlaneTheme.reducedMotion
    val pressed by source.collectIsPressedAsState()
    val target = if (pressed) 1f - (1f - pressedScale) * PitlaneMotion.amplitude(reduced) else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(PitlaneMotion.duration(PitlaneMotion.PRESS_MS, reduced), easing = FastOutSlowInEasing),
        label = "pressScale",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Clickable with a light vibration on every tap. Put it after the background, so the ripple is drawn on top. */
@Composable
internal fun Modifier.hapticClickable(
    source: MutableInteractionSource,
    onClick: () -> Unit,
    onClickLabel: String? = null,
    role: Role? = Role.Button,
    enabled: Boolean = true,
): Modifier {
    val haptic = LocalHapticFeedback.current
    return this.clickable(
        interactionSource = source,
        indication = LocalIndication.current,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
    ) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

/** Plain button-like area: micro-scale, clip to [shape], ripple and vibration. */
@Composable
internal fun Modifier.pitlaneClickable(
    onClick: () -> Unit,
    shape: Shape = RectangleShape,
    onClickLabel: String? = null,
    role: Role? = Role.Button,
    pressedScale: Float = PitlaneMotion.BUTTON_PRESSED_SCALE,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return this
        .pressScale(source, pressedScale)
        .clip(shape)
        .hapticClickable(source, onClick, onClickLabel, role)
}

/**
 * Entrance of a block: fade and a short rise (ease-out, 300 ms), each block [index] 60 ms after the
 * previous. With [alreadyShown] the block is drawn at once, so coming back to a screen does not replay it.
 */
@Composable
internal fun Modifier.staggeredEntrance(index: Int, alreadyShown: Boolean): Modifier {
    val reduced = PitlaneTheme.reducedMotion
    val progress = remember { Animatable(if (alreadyShown) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!alreadyShown) {
            delay(index * PitlaneMotion.STAGGER_MS)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = PitlaneMotion.duration(PitlaneMotion.ENTER_MS, reduced),
                    easing = LinearOutSlowInEasing,
                ),
            )
        }
    }
    val risePx = with(LocalDensity.current) { 16.dp.toPx() } * PitlaneMotion.amplitude(reduced)
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * risePx
    }
}
