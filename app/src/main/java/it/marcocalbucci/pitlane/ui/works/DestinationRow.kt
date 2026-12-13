package it.marcocalbucci.pitlane.ui.works

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder as FolderIcon
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R

/** Deeper levels share the same indentation, so names keep room on narrow screens. */
private const val MAX_INDENT_DEPTH = 6

/** One row of a destination tree, shared by the folder and the work "Sposta" panels. */
@Composable
internal fun DestinationRow(
    destination: FolderDestination,
    name: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    val color = if (destination.kind == DestinationKind.Selectable) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 56.dp)
            .padding(start = (minOf(destination.depth, MAX_INDENT_DEPTH) * 24).dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The whole row is the control.
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Icon(
            imageVector = Icons.Filled.FolderIcon,
            contentDescription = null,
            tint = color,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.titleMedium, color = color)
            if (destination.kind == DestinationKind.Current) {
                Text(
                    text = stringResource(R.string.works_folder_move_current),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
