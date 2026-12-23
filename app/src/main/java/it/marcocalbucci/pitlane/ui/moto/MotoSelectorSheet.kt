package it.marcocalbucci.pitlane.ui.moto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import it.marcocalbucci.pitlane.ui.components.PitlaneMotion
import it.marcocalbucci.pitlane.ui.components.pitlaneClickable
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.ui.components.BottomSheetForm

/**
 * Moto selector (bottom sheet): the active one is marked with the word "Attiva", not only with
 * a color. "Aggiungi moto" opens the creation form.
 */
@Composable
fun MotoSelectorSheet(
    motorcycles: List<Motorcycle>,
    activeId: String,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    BottomSheetForm(
        title = stringResource(R.string.moto_selector_title),
        onDismissRequest = onDismissRequest,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            motorcycles.forEach { motorcycle ->
                MotorcycleListItem(
                    motorcycle = motorcycle,
                    isActive = motorcycle.id == activeId,
                    onClick = { onSelect(motorcycle.id) },
                )
            }
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.moto_add)) },
            leadingContent = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.pitlaneClickable(onClick = onAdd, shape = RoundedCornerShape(16.dp)),
        )
    }
}

/** One motorcycle row: name, brand/model/year/plate and the "Attiva" label if it is the active one. */
@Composable
fun MotorcycleListItem(
    motorcycle: Motorcycle,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = motorcycleSummary(motorcycle)
    ListItem(
        headlineContent = { Text(motorcycle.name, fontWeight = FontWeight.Bold) },
        supportingContent = if (summary != null) {
            { Text(summary) }
        } else {
            null
        },
        trailingContent = if (isActive) {
            {
                Text(
                    text = stringResource(R.string.moto_active_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier
            .pitlaneClickable(
                onClick = onClick,
                shape = RoundedCornerShape(16.dp),
                pressedScale = PitlaneMotion.CARD_PRESSED_SCALE,
            )
            .background(PitlaneTheme.glass.surfaceStart),
    )
}
