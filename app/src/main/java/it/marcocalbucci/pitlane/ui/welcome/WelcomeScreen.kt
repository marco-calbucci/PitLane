package it.marcocalbucci.pitlane.ui.welcome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.marcocalbucci.pitlane.R
import it.marcocalbucci.pitlane.domain.rules.MotorcycleValidator
import it.marcocalbucci.pitlane.ui.components.GlassSurface
import it.marcocalbucci.pitlane.ui.components.GlassSwitch
import it.marcocalbucci.pitlane.ui.components.GlassWideButton
import it.marcocalbucci.pitlane.ui.components.hapticClickable
import it.marcocalbucci.pitlane.ui.components.pressScale
import it.marcocalbucci.pitlane.ui.moto.MotoFormError
import it.marcocalbucci.pitlane.ui.moto.MotoFormState
import it.marcocalbucci.pitlane.ui.moto.MotoFormViewModel
import it.marcocalbucci.pitlane.ui.theme.PitlaneTheme
import it.marcocalbucci.pitlane.ui.theme.pitlaneBackground

// Concentric radii: card 28, padding 16, inner controls 12.
private val CardShape = RoundedCornerShape(28.dp)
private val InnerShape = RoundedCornerShape(12.dp)

/** Above this font scale "Anno" and "Targa" are stacked instead of side by side. */
private const val STACK_FONT_SCALE = 1.3f

/**
 * First start (and after deleting the last motorcycle): creating a motorcycle is mandatory, there is
 * no way out. When it is saved the app root switches to the Home by itself.
 */
@Composable
fun WelcomeScreen(viewModel: MotoFormViewModel, onImportBackup: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) {
        if (state.saved) viewModel.consumeSaved()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pitlaneBackground(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            BrandBar()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Intro()
                BikeCard(state, viewModel)
                GlassWideButton(
                    text = stringResource(R.string.backup_import),
                    onClick = onImportBackup,
                    enabled = !state.saving,
                )
                PrivacyNote()
            }
        }
    }
}

@Composable
private fun BrandBar() {
    val colors = MaterialTheme.colorScheme
    val glass = PitlaneTheme.glass
    val appName = stringResource(R.string.app_name)
    val first = stringResource(R.string.welcome_brand_first)
    val second = stringResource(R.string.welcome_brand_second)
    val markShape = remember {
        GenericShape { size, _ ->
            moveTo(0f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width * 0.72f, size.height)
            lineTo(0f, size.height)
            close()
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp)
            .clearAndSetSemantics { contentDescription = appName },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(markShape)
                .background(glass.accent)
                .drawBehind {
                    drawLine(
                        color = glass.backgroundBase,
                        start = Offset(size.width * 0.82f, 0f),
                        end = Offset(size.width * 0.32f, size.height),
                        strokeWidth = 4.dp.toPx(),
                    )
                },
        )
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(first) }
                withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(second) }
            },
            style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 0.075.em),
            color = colors.onBackground,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun Intro() {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kicker(stringResource(R.string.welcome_eyebrow))
        Text(
            text = stringResource(R.string.welcome_title),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.04).em,
            ),
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.welcome_message),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

/** Small spaced uppercase label above a title. */
@Composable
private fun Kicker(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.15.em,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun BikeCard(state: MotoFormState, viewModel: MotoFormViewModel) {
    val colors = MaterialTheme.colorScheme
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = CardShape) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Kicker(stringResource(R.string.welcome_card_kicker))
                    Text(
                        text = stringResource(R.string.welcome_card_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Text(
                    text = stringResource(R.string.welcome_required_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }

            BikeFields(state, viewModel)
            HoursPanel(checked = state.usesHours, onCheckedChange = viewModel::onUsesHoursChange)

            Text(
                text = stringResource(R.string.welcome_form_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            CreateButton(onClick = viewModel::save, enabled = !state.saving)
            if (state.failed) {
                Text(
                    text = stringResource(R.string.moto_save_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

@Composable
private fun BikeFields(state: MotoFormState, viewModel: MotoFormViewModel) {
    val nameFocus = remember { FocusRequester() }
    val yearFocus = remember { FocusRequester() }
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

    // After a rejected save the first wrong field takes the focus.
    LaunchedEffect(state.errors) {
        when {
            nameError != null -> nameFocus.requestFocus()
            yearError != null -> yearFocus.requestFocus()
        }
    }

    WelcomeField(
        value = state.name,
        onValueChange = viewModel::onNameChange,
        label = stringResource(R.string.welcome_name_label),
        placeholder = stringResource(R.string.welcome_name_placeholder),
        error = nameError,
        modifier = Modifier.focusRequester(nameFocus),
        leadingIcon = {
            Icon(
                painter = painterResource(R.drawable.ic_welcome_bike),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        },
        keyboardOptions = wordsKeyboard(),
    )
    WelcomeField(
        value = state.brand,
        onValueChange = viewModel::onBrandChange,
        label = stringResource(R.string.moto_field_brand),
        keyboardOptions = wordsKeyboard(),
    )
    WelcomeField(
        value = state.model,
        onValueChange = viewModel::onModelChange,
        label = stringResource(R.string.moto_field_model),
        keyboardOptions = wordsKeyboard(),
    )

    val year: @Composable (Modifier) -> Unit = { modifier ->
        WelcomeField(
            value = state.year,
            onValueChange = viewModel::onYearChange,
            label = stringResource(R.string.welcome_year_short),
            error = yearError,
            modifier = modifier.focusRequester(yearFocus),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Next,
            ),
        )
    }
    val plate: @Composable (Modifier) -> Unit = { modifier ->
        WelcomeField(
            value = state.plate,
            onValueChange = viewModel::onPlateChange,
            label = stringResource(R.string.welcome_plate_short),
            modifier = modifier,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ImeAction.Done,
            ),
            onDone = viewModel::save,
        )
    }
    if (LocalDensity.current.fontScale > STACK_FONT_SCALE) {
        year(Modifier.fillMaxWidth())
        plate(Modifier.fillMaxWidth())
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            year(Modifier.weight(1f))
            plate(Modifier.weight(1f))
        }
    }
}

private fun wordsKeyboard() = KeyboardOptions(
    capitalization = KeyboardCapitalization.Words,
    imeAction = ImeAction.Next,
)

@Composable
private fun WelcomeField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    onDone: (() -> Unit)? = null,
) {
    val glass = PitlaneTheme.glass
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = if (placeholder != null) ({ Text(placeholder) }) else null,
        leadingIcon = leadingIcon,
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null) ({ Text(error) }) else null,
        keyboardOptions = keyboardOptions,
        keyboardActions = if (onDone != null) {
            KeyboardActions(onDone = { onDone() })
        } else {
            KeyboardActions.Default
        },
        shape = InnerShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = glass.surfaceStart,
            unfocusedContainerColor = glass.surfaceEnd,
            errorContainerColor = glass.surfaceEnd,
            unfocusedBorderColor = colors.outlineVariant,
        ),
    )
}

@Composable
private fun HoursPanel(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(InnerShape)
            .background(colors.tertiary.copy(alpha = 0.08f))
            .border(1.dp, PitlaneTheme.glass.divider, InnerShape)
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Switch)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.moto_uses_hours),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.moto_uses_hours_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        GlassSwitch(checked = checked)
    }
}

@Composable
private fun CreateButton(onClick: () -> Unit, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .pressScale(source)
            .clip(InnerShape)
            .background(colors.primary)
            .hapticClickable(source, onClick, role = Role.Button, enabled = enabled)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Text(
            text = stringResource(R.string.welcome_create),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.onPrimary,
            maxLines = 1,
            softWrap = false,
        )
        Icon(
            painter = painterResource(R.drawable.ic_welcome_arrow),
            contentDescription = null,
            tint = colors.onPrimary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun PrivacyNote() {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_welcome_shield),
            contentDescription = null,
            tint = colors.tertiary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.welcome_privacy_note),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}
