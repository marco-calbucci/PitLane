package it.marcocalbucci.pitlane.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme

/** Text field of the glass template: translucent fill, radius 12, label on the border. */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: (@Composable () -> Unit)? = null,
    suffix: String? = null,
) {
    val glass = PitlaneTheme.glass
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = if (placeholder != null) ({ Text(placeholder) }) else null,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        maxLines = if (singleLine) 1 else 3,
        readOnly = readOnly,
        keyboardOptions = keyboardOptions,
        trailingIcon = trailingIcon,
        suffix = if (suffix != null) ({ Text(suffix) }) else null,
        isError = error != null,
        supportingText = if (error != null) ({ Text(error) }) else null,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = glass.surfaceStart,
            unfocusedContainerColor = glass.surfaceEnd,
            errorContainerColor = glass.surfaceEnd,
            unfocusedBorderColor = colors.outlineVariant,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Same field, for panels that control the cursor position. */
@Composable
fun GlassTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val glass = PitlaneTheme.glass
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        isError = error != null,
        supportingText = if (error != null) ({ Text(error) }) else null,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = glass.surfaceStart,
            unfocusedContainerColor = glass.surfaceEnd,
            errorContainerColor = glass.surfaceEnd,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Visual only switch with the accent track: the row around it handles the click. */
@Composable
fun GlassSwitch(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPrimary,
            checkedTrackColor = colors.primary,
            uncheckedThumbColor = colors.surfaceContainerLowest,
            uncheckedTrackColor = colors.surfaceVariant,
            uncheckedBorderColor = colors.outlineVariant,
        ),
    )
}

/** Main action of a panel ("Salva"): filled, radius 16, micro-scale and vibration. */
@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (destructive) colors.error else colors.primary
    val content = if (destructive) colors.onError else colors.onPrimary
    GlassButtonBox(text, onClick, enabled, container, content, icon)
}

/** Secondary action of a panel ("Annulla"): text only, in the accent color. */
@Composable
fun GlassCancelButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    GlassButtonBox(text, onClick, enabled, Color.Transparent, MaterialTheme.colorScheme.primary)
}

@Composable
private fun GlassButtonBox(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    container: Color,
    content: Color,
    icon: ImageVector? = null,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 112.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .pressScale(source)
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .hapticClickable(source, onClick, role = Role.Button, enabled = enabled)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (icon != null) {
                Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = content,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
