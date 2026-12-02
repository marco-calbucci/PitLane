package it.marcocalbucci.pitlane.ui.moto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.rules.MotorcycleValidator

/** Fields shared by the Welcome screen, "Nuova moto" and the motorcycle detail. */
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

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = state.name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.moto_field_name)) },
            singleLine = true,
            isError = nameError != null,
            supportingText = if (nameError != null) {
                { Text(nameError) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )
        OutlinedTextField(
            value = state.brand,
            onValueChange = onBrandChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.moto_field_brand)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )
        OutlinedTextField(
            value = state.model,
            onValueChange = onModelChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.moto_field_model)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next,
            ),
        )
        OutlinedTextField(
            value = state.year,
            onValueChange = onYearChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.moto_field_year)) },
            singleLine = true,
            isError = yearError != null,
            supportingText = if (yearError != null) {
                { Text(yearError) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            ),
        )
        OutlinedTextField(
            value = state.plate,
            onValueChange = onPlateChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.moto_field_plate)) },
            singleLine = true,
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.moto_uses_hours),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.moto_uses_hours_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.usesHours, onCheckedChange = null)
        }
    }
}
