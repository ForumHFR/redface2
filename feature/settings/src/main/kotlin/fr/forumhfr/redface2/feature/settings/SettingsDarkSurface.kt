package fr.forumhfr.redface2.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone
import fr.forumhfr.redface2.core.domain.preferences.DarkSurfaceTone.Adjustable
import fr.forumhfr.redface2.core.domain.preferences.ThemeColorPreferences
import fr.forumhfr.redface2.core.ui.rememberDarkSurfaceColor
import kotlin.math.roundToInt

internal const val DARK_SURFACE_HEX_TAG = "dark_surface_hex"

/** Only the gesture and uncommitted text belong to this visit. The ViewModel owns pending writes. */
internal class DarkSurfaceEditor {
    var previewDark by mutableStateOf(false)
    var drag by mutableStateOf<Adjustable?>(null)
    var draft by mutableStateOf<String?>(null)
    var invalid by mutableStateOf(false)
    var correction by mutableStateOf<DarkSurfaceInput?>(null)

    fun edit(text: String? = null) {
        previewDark = true
        draft = text
        invalid = false
        correction = null
    }
}

@Composable
internal fun DarkSurfaceToneSetting(
    preferences: ThemeColorPreferences,
    editor: DarkSurfaceEditor,
    enabled: Boolean,
    onIntent: (SettingsIntent) -> Unit,
) {
    val tone = preferences.darkSurfaceTone
    val rgb = rememberDarkSurfaceColor(preferences).toRgb()
    // Sent with every edit: a tap can follow a reset that Compose has not rendered yet.
    val original = preferences.copy(darkSurfaceTone = DarkSurfaceTone.MaterialTinted)
    val materialLevel = rememberDarkSurfaceColor(original).toRgb().toDarkSurfaceInput().level
    val current = tone.editable(materialLevel)
    fun edit(level: Int? = null, delta: Int = 0, tinted: Boolean? = null) {
        editor.edit()
        onIntent(SettingsIntent.DarkSurfaceEdited(materialLevel, level, delta, tinted))
    }
    DarkShortcuts(tone, enabled) { edit(level = it) }
    DarkSlider(
        current = current,
        hex = rgb.toThemeAccentHex(),
        enabled = enabled,
        actions = DarkSliderActions(
            onStep = { edit(delta = it) },
            onDrag = { level ->
                editor.edit()
                editor.drag = current.copy(level = level)
            },
            onFinish = {
                editor.drag?.let { edit(level = it.level) }
                editor.drag = null
            },
        ),
    )
    DarkHexField(editor, rgb, enabled) { edit(level = it) }
    ColorsToggleRow(
        title = stringResource(R.string.settings_colors_dark_tint),
        description = stringResource(R.string.settings_colors_dark_tint_description),
        checked = current.tinted,
        enabled = enabled,
        onCheckedChange = { edit(tinted = it) },
    )
    TextButton(
        onClick = {
            editor.edit()
            onIntent(SettingsIntent.DarkSurfaceToneChanged(DarkSurfaceTone.MaterialTinted))
        },
        enabled = enabled && tone != DarkSurfaceTone.MaterialTinted,
    ) {
        Text(stringResource(R.string.settings_colors_dark_reset))
    }
}

private fun Color.toRgb(): Int = toArgb() and 0xFFFFFF

@Composable
private fun DarkShortcuts(tone: DarkSurfaceTone, enabled: Boolean, onSelect: (Int) -> Unit) {
    val selected = when (tone) {
        DarkSurfaceTone.MaterialTinted -> null
        DarkSurfaceTone.Amoled -> 0
        is Adjustable -> tone.level
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val choices = listOf(
            0 to R.string.settings_colors_dark_black,
            18 to R.string.settings_colors_dark_grey,
            Adjustable.MAX_LEVEL to R.string.settings_colors_surface_redface1_gray,
        )
        choices.forEach { (level, label) ->
            FilterChip(
                selected = selected == level,
                enabled = enabled,
                onClick = { onSelect(level) },
                modifier = Modifier.heightIn(min = 48.dp),
                leadingIcon = { ColorSwatch(level * 0x010101, enabled, Modifier.size(16.dp)) },
                label = { Text(stringResource(label)) },
            )
        }
    }
}

private class DarkSliderActions(val onStep: (Int) -> Unit, val onDrag: (Int) -> Unit, val onFinish: () -> Unit)

@Composable
private fun DarkSlider(current: Adjustable, hex: String, enabled: Boolean, actions: DarkSliderActions) {
    val label = stringResource(R.string.settings_colors_dark_brightness)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton(enabled && current.level > 0, R.string.settings_colors_darker, "−") { actions.onStep(-1) }
            Slider(
                value = current.level.toFloat(),
                onValueChange = { actions.onDrag(it.roundToInt()) },
                onValueChangeFinished = actions.onFinish,
                enabled = enabled,
                valueRange = 0f..Adjustable.MAX_LEVEL.toFloat(),
                steps = Adjustable.MAX_LEVEL - 1,
                // TalkBack needs the steps, but 33 marks would clutter the track.
                colors = SliderDefaults.colors(
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                    disabledActiveTickColor = Color.Transparent,
                    disabledInactiveTickColor = Color.Transparent,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = label
                        stateDescription = hex
                    },
            )
            StepButton(enabled && current.level < Adjustable.MAX_LEVEL, R.string.settings_colors_lighter, "+") {
                actions.onStep(1)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 48.dp).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.settings_colors_dark_black), style = MaterialTheme.typography.labelSmall)
            Text(stringResource(R.string.settings_colors_grey), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StepButton(enabled: Boolean, label: Int, symbol: String, onClick: () -> Unit) {
    val description = stringResource(label)
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        )
    }
}

@Composable
private fun DarkHexField(editor: DarkSurfaceEditor, rgb: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    fun commit() {
        val draft = editor.draft ?: return
        val input = parseThemeAccentHexOrNull(draft)?.toDarkSurfaceInput()
        if (input == null) {
            editor.invalid = true
        } else {
            onSelect(input.level)
            editor.correction = input
        }
    }
    OutlinedTextField(
        value = editor.draft ?: rgb.toThemeAccentHex(),
        onValueChange = { editor.edit(it) },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(DARK_SURFACE_HEX_TAG)
            .onFocusChanged {
                if (it.isFocused) editor.previewDark = true
                if (focused && !it.isFocused) commit()
                focused = it.isFocused
            },
        enabled = enabled,
        singleLine = true,
        label = { Text(stringResource(R.string.settings_colors_dark_value)) },
        trailingIcon = { ColorSwatch(rgb, enabled) },
        isError = editor.invalid,
        supportingText = { DarkHexMessage(editor) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(
            onDone = {
                commit()
                focusManager.clearFocus()
            },
        ),
    )
}

@Composable
private fun DarkHexMessage(editor: DarkSurfaceEditor) {
    val messages = buildList {
        if (editor.invalid) add(stringResource(R.string.settings_colors_dark_invalid))
        if (editor.correction?.clipped == true) add(stringResource(R.string.settings_colors_dark_clipped))
        if (editor.correction?.colored == true) add(stringResource(R.string.settings_colors_dark_colored))
    }
    if (messages.isNotEmpty()) {
        Text(
            text = messages.joinToString(" "),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
