package it.marcocalbucci.pitlane.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Large thumb-zone action (Home shortcuts, "Inizia giro"): full width, at least 56 dp tall. */
@Composable
fun BigActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    emphasized: Boolean = true,
) {
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
    val buttonModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    if (emphasized) {
        Button(onClick = onClick, modifier = buttonModifier, content = content)
    } else {
        OutlinedButton(onClick = onClick, modifier = buttonModifier, content = content)
    }
}
