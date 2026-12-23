package it.marcocalbucci.pitlane.ui.moto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.rules.MotorcycleValidator
import it.marcocalbucci.pitlane.ui.components.GlassSwitch
import it.marcocalbucci.pitlane.ui.components.GlassTextField

/** Fields of "Nuova moto" and of the motorcycle detail, in the glass style. */
@Composable
fun MotoFormFields(
    state: MotoFormState,
    onNameChange: (String) -> Unit,
    onBrandChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onYearChange: (String) -> Unit,
    onPlateChange: (String) -> Unit,
    onUsesHoursChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nameError = when {
        MotoFormError.NameEmpty in state.errors -> stringResource(R.string.moto_error_name_empty)
        MotoFormError.NameTooLong in state.errors ->
            stringResource(R.string.moto_error_name_too_long, MotorcycleValidator.NAME_MAX_LENGTH)
        else -> null
    }
    val yearError = if (MotoFormError.YearOutOfRange in state.errors) {
        stringResource(R.string.moto_error_year)
    } else {
        null
    }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassTextField(
            value = state.name,
            onValueChange = onNameChange,
            label = stringResource(R.string.moto_field_name),
            error = nameError,
            keyboardOptions = words,
        )
        GlassTextField(
            value = state.brand,
            onValueChange = onBrandChange,
            label = stringResource(R.string.moto_field_brand),
            keyboardOptions = words,
        )
        GlassTextField(
            value = state.model,
            onValueChange = onModelChange,
            label = stringResource(R.string.moto_field_model),
            keyboardOptions = words,
        )
        GlassTextField(
            value = state.year,
            onValueChange = onYearChange,
            label = stringResource(R.string.moto_field_year),
            error = yearError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        )
        GlassTextField(
            value = state.plate,
            onValueChange = onPlateChange,
            label = stringResource(R.string.moto_field_plate),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done,
            ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(
                    value = state.usesHours,
                    onValueChange = onUsesHoursChange,
                    role = Role.Switch,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.moto_uses_hours),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(R.string.moto_uses_hours_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GlassSwitch(checked = state.usesHours)
        }
    }
}
