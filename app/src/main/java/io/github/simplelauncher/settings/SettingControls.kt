package io.github.simplelauncher.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import kotlin.math.roundToInt

/** Test tag of [SliderRow]'s slider. */
const val SLIDER_TAG = "setting-slider"

/** A setting that is on or off; the whole row toggles. */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, summary: String? = null, enabled: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** A number in [range], in steps of [step]; [onChange] gets the value when the finger lifts. */
@Composable
fun SliderRow(
    title: String,
    value: Int,
    range: IntRange,
    step: Int,
    /** A string resource with one integer argument, e.g. "%1$d %%". */
    @StringRes format: Int,
    onChange: (Int) -> Unit,
    enabled: Boolean = true,
) {
    var dragging by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val snapped = snap(dragging, range, step)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(stringResource(format, snapped), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = dragging,
            onValueChange = { dragging = it },
            onValueChangeFinished = { onChange(snap(dragging, range, step)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
            enabled = enabled,
            modifier = Modifier.testTag(SLIDER_TAG),
        )
    }
}

private fun snap(v: Float, range: IntRange, step: Int): Int =
    (range.first + ((v - range.first) / step).roundToInt() * step).coerceIn(range.first, range.last)

/** Pick one of [options] (value to label); [icon] draws an optional picture before each label. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    icon: (@Composable (T) -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
                options.forEach { (value, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onPick(value) })
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(selected = value == selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        if (icon != null) {
                            icon(value)
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

private val SWATCHES = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF9E9E9E, 0xFFF44336, 0xFFFF9800, 0xFFFFEB3B,
    0xFF4CAF50, 0xFF009688, 0xFF03A9F4, 0xFF3F51B5, 0xFF9C27B0, 0xFFE91E63,
)

/** A colour: one of 12 swatches, "Default" (null), or a typed hex value. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorDialog(title: String, color: Long?, defaultLabel: String, onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    var hex by rememberSaveable { mutableStateOf(color?.let { "#%08X".format(it) } ?: "") }
    val parsed = parseHexColor(hex)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SWATCHES.forEach { swatch ->
                        Box(
                            Modifier
                                .size(36.dp)
                                .background(Color(swatch), CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { onPick(swatch) },
                        )
                    }
                }
                TextButton(onClick = { onPick(null) }) { Text(defaultLabel) }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { hex = it.trim() },
                    label = { Text(stringResource(R.string.settings_color_hex)) },
                    singleLine = true,
                    isError = hex.isNotEmpty() && parsed == null,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(parsed) }, enabled = parsed != null) { Text(stringResource(R.string.dialog_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}

/** "#RRGGBB" (opaque) or "#AARRGGBB", with or without "#", as ARGB; null if it isn't one. */
fun parseHexColor(text: String): Long? {
    val digits = text.trim().removePrefix("#")
    if (digits.length != 6 && digits.length != 8) return null
    if (!digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    val value = digits.toLongOrNull(16) ?: return null
    return if (digits.length == 6) 0xFF000000 or value else value
}

/** A setting with a few named values: the row shows the current one, a tap opens the choices. */
@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit, enabled: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingRow(title, options.firstOrNull { it.first == selected }?.second, onClick = { open = true }, enabled = enabled)
    if (open) {
        ChoiceDialog(
            title = title,
            options = options,
            selected = selected,
            onPick = {
                open = false
                if (it != selected) onPick(it)
            },
            onDismiss = { open = false },
        )
    }
}

/** A colour setting: the row shows the hex value (or [defaultLabel]), a tap opens [ColorDialog]. */
@Composable
fun ColorRow(title: String, color: Long?, defaultLabel: String, onPick: (Long?) -> Unit, enabled: Boolean = true) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingRow(title, color?.let { "#%06X".format(it and 0xFFFFFF) } ?: defaultLabel, onClick = { open = true }, enabled = enabled)
    if (open) {
        ColorDialog(
            title = title,
            color = color,
            defaultLabel = defaultLabel,
            onPick = {
                open = false
                onPick(it)
            },
            onDismiss = { open = false },
        )
    }
}

/** An opacity in percent, 0–100 in steps of 5. */
@Composable
fun OpacityRow(value: Int, onChange: (Int) -> Unit, enabled: Boolean = true) {
    SliderRow(
        title = stringResource(R.string.settings_opacity),
        value = value,
        range = 0..100,
        step = 5,
        format = R.string.settings_percent,
        onChange = onChange,
        enabled = enabled,
    )
}
