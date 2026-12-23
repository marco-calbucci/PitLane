package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder as FolderIcon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.model.Work
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.StatusBadge
import it.marcocalbucci.pitlane.ui.components.hapticClickable
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.components.pressScale
import it.marcocalbucci.pitlane.ui.maintenance.PrimaryActionButton
import it.marcocalbucci.pitlane.ui.screens.kickerStyle
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme

/** Accent link with a plus, at the bottom of a card. */
@Composable
internal fun AddLink(text: String, onClick: () -> Unit, enabled: Boolean) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(text = text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Main action of a work screen, on a translucent bar above the navigation bar (as in Manutenzioni). */
@Composable
internal fun WorkActionBar(text: String, onClick: () -> Unit, icon: ImageVector? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
    ) {
        HorizontalDivider(color = PitlaneTheme.glass.divider)
        PrimaryActionButton(
            text = text,
            icon = icon,
            onClick = onClick,
            modifier = Modifier
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
    }
}

/** Heading of the "Lavori" section: workshop and motorcycle, big title, short description. */
@Composable
internal fun WorksHeading(motorcycleName: String) {
    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.works_page_kicker, motorcycleName).uppercase(),
            style = kickerStyle(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.nav_works),
            style = MaterialTheme.typography.headlineLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-1).sp,
            ),
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.works_page_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A glass card: kicker, title, an optional count on the right, then [content]. */
@Composable
internal fun WorksSection(
    kicker: String,
    title: String,
    count: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = kicker.uppercase(),
                        style = kickerStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.semantics { heading() },
                    )
                }
                if (count != null) {
                    Text(
                        text = count.uppercase(),
                        style = kickerStyle().copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                action?.invoke()
            }
            content()
        }
    }
}

/** Round 48 dp button of the top bar. */
@Composable
internal fun RoundActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .pressScale(source)
            .clip(CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .then(
                if (enabled) {
                    Modifier.hapticClickable(source, onClick, role = Role.Button)
                } else {
                    Modifier.semantics { disabled() }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f),
        )
    }
}

/** One folder inside a [WorksSection]. [menu] is null for folders that cannot be changed. */
@Composable
internal fun FolderRow(
    folder: Folder,
    onClick: () -> Unit,
    menu: (@Composable () -> Unit)?,
) {
    val primary = MaterialTheme.colorScheme.primary
    val tileShape = RoundedCornerShape(12.dp)
    HorizontalDivider(color = PitlaneTheme.glass.divider)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pitlaneClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.works_open_folder),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 72.dp)
            .padding(start = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(tileShape)
                .background(primary.copy(alpha = 0.1f))
                .border(1.dp, primary.copy(alpha = 0.2f), tileShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Icons.Filled.FolderIcon, contentDescription = null, tint = primary)
        }
        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f),
        )
        if (menu != null) {
            menu()
        } else {
            // Same width as the menu button, so the rows stay aligned.
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One work inside a [WorksSection]. */
@Composable
internal fun WorkRow(work: Work, onClick: () -> Unit) {
    HorizontalDivider(color = PitlaneTheme.glass.divider)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Clickable merges the row: title and status are read together by the screen reader.
            .pitlaneClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.works_open_work),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = work.title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        StatusBadge(status = work.status.toBadge())
    }
}

/** A short note at the bottom of a card: a bold first part and a message. */
@Composable
internal fun WorksNote(title: String, message: String) {
    Column(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
