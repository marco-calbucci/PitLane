package it.marcocalbucci.pitlane.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme

/**
 * Frosted-glass surface of the template: a translucent gradient, a light edge, a thin highlight on
 * the top border and a soft shadow. With [onClick] the whole surface is a button: it shrinks a little
 * while pressed, shows the ripple and vibrates lightly.
 *
 * Radii follow the concentric rule: a surface inside another with padding P gets radius R - P.
 * The blur of what is behind is not drawn: the translucent gradient already reads well on the
 * screen background (no extra library).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = PitlaneTheme.glass
    val source = interactionSource ?: remember { MutableInteractionSource() }
    var chain = modifier
    if (onClick != null) {
        chain = chain.pressScale(source, PitlaneMotion.CARD_PRESSED_SCALE)
    }
    chain = chain
        .shadow(
            elevation = 4.dp,
            shape = shape,
            ambientColor = glass.shadow,
            spotColor = glass.shadow,
        )
        .clip(shape)
        .background(Brush.linearGradient(listOf(glass.surfaceStart, glass.surfaceEnd)))
        .border(1.dp, glass.edge, shape)
        .drawBehind {
            drawLine(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, glass.highlight, Color.Transparent)),
                start = Offset(size.width * 0.1f, 0.5f),
                end = Offset(size.width * 0.9f, 0.5f),
                strokeWidth = 1.dp.toPx(),
            )
        }
    if (onClick != null) {
        chain = chain.hapticClickable(source, onClick, onClickLabel)
    }
    Column(modifier = chain, content = content)
}
