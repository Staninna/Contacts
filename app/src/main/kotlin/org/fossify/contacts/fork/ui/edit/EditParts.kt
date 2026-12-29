package org.fossify.contacts.fork.ui.edit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.fossify.contacts.R
import org.fossify.contacts.fork.ui.common.LeadingIcon
import org.fossify.contacts.fork.ui.common.SegmentGap
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.SegmentedRow
import org.fossify.contacts.fork.ui.common.animatedSegmentShape
import org.fossify.contacts.fork.ui.common.segmentPosition
import java.time.Instant
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneOffset

/**
 * A text field as one row of a rounded group. The row takes the place of the field's own box, so
 * it lights up and rounds its corners while you type in it. [below] sits under the text, for the
 * kind of number and the like.
 */
@Composable
internal fun FieldRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    position: SegmentPosition,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    singleLine: Boolean = true,
    wantsFocus: Boolean = false,
    onFocused: () -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    if (wantsFocus) {
        LaunchedEffect(Unit) {
            runCatching { focus.requestFocus() }
            onFocused()
        }
    }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = animatedSegmentShape(position, active = focused),
        color = if (focused) colors.surfaceContainerHighest else colors.surfaceContainer,
    ) {
        Column {
            // Without an icon the text still starts where it does in the row that has one.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = if (icon == null) 56.dp else 16.dp, end = 4.dp)) {
                if (icon != null) LeadingIcon(icon)
                TextField(
                    value = value,
                    onValueChange = onChange,
                    label = { Text(label) },
                    singleLine = singleLine,
                    interactionSource = interaction,
                    keyboardOptions = KeyboardOptions(
                        capitalization = capitalization,
                        keyboardType = keyboard,
                        imeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus),
                )
                trailing?.invoke()
            }
            if (below != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = if (icon == null) 16.dp else 72.dp, end = 16.dp, bottom = 8.dp),
                ) { below() }
            }
        }
    }
}

/** The last row of a group, which springs open another line above it. */
@Composable
internal fun AddRow(text: String, position: SegmentPosition, onClick: () -> Unit) {
    SegmentedRow(position = position, onClick = onClick, minHeight = 56.dp) {
        LeadingIcon(Icons.Rounded.Add)
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * Rows that spring open when they are added and closed when they are removed. A removed row is
 * still drawn while it closes, so it is kept here until it is gone. [last] is the add button.
 */
@Composable
internal fun <T> SpringyRows(items: List<T>, keyOf: (T) -> Long, last: @Composable (SegmentPosition) -> Unit, row: @Composable (T, SegmentPosition) -> Unit) {
    class Entry(var item: T, val visible: MutableTransitionState<Boolean>)

    val entries = remember { mutableListOf<Entry>() }
    val ready = remember { booleanArrayOf(false) }
    var round by remember { mutableIntStateOf(0) }
    val shown = remember(items, round) {
        items.forEachIndexed { index, item ->
            val entry = entries.firstOrNull { keyOf(it.item) == keyOf(item) }
            if (entry != null) {
                entry.item = item
                entry.visible.targetState = true
            } else {
                val before = items.getOrNull(index - 1)?.let { b -> entries.indexOfFirst { keyOf(it.item) == keyOf(b) } } ?: -1
                entries.add(before + 1, Entry(item, MutableTransitionState(!ready[0]).apply { targetState = true }))
            }
        }
        entries.forEach { entry -> if (items.none { keyOf(it) == keyOf(entry.item) }) entry.visible.targetState = false }
        entries.removeAll { !it.visible.targetState && it.visible.isIdle && !it.visible.currentState }
        ready[0] = true
        entries.toList()
    }
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val count = shown.count { it.visible.targetState } + 1
    Column {
        var index = 0
        shown.forEach { entry ->
            val position = segmentPosition(index.coerceAtMost(count - 1), count)
            if (entry.visible.targetState) index++
            key(keyOf(entry.item)) {
                AnimatedVisibility(
                    visibleState = entry.visible,
                    enter = expandVertically(spatial) + fadeIn(effects),
                    exit = shrinkVertically(spatial) + fadeOut(effects),
                ) {
                    Box(Modifier.padding(bottom = SegmentGap)) { row(entry.item, position) }
                }
                if (!entry.visible.targetState && entry.visible.isIdle) LaunchedEffect(Unit) { round++ }
            }
        }
        last(if (count == 1) SegmentPosition.Single else SegmentPosition.Last)
    }
}

/** The kinds a line can be, "Mobile" or "Work", with a label of your own as the last choice. */
@Composable
internal fun KindChip(
    kinds: List<Pair<Int, String>>,
    type: Int,
    label: String,
    text: String,
    customType: Int?,
    onPick: (type: Int, label: String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(text) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = stringResource(R.string.fork_choose_kind)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            kinds.forEach { (kind, title) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    trailingIcon = { if (kind == type) Icon(Icons.Rounded.Check, contentDescription = null) },
                    onClick = {
                        open = false
                        onPick(kind, "")
                    },
                )
            }
            if (customType != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fork_own_label)) },
                    onClick = {
                        open = false
                        naming = true
                    },
                )
            }
        }
    }
    if (naming && customType != null) {
        TextDialog(
            title = stringResource(R.string.fork_own_label_title),
            initial = if (type == customType) label else "",
            confirm = stringResource(android.R.string.ok),
            onDismiss = { naming = false },
            onConfirm = {
                naming = false
                onPick(customType, it)
            },
        )
    }
}

/** Asks for one short text, a label or a name. An empty one can't be confirmed. */
@Composable
internal fun TextDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** Dates as Android stores them: "1990-04-12", or "--04-12" when nobody knows the year. */
internal object StoredDate {
    fun parse(value: String): Pair<LocalDate, Boolean>? = runCatching {
        val text = value.trim()
        if (text.startsWith("--")) {
            // A leap year, so 29 February can be shown.
            MonthDay.parse(text).atYear(2000) to false
        } else {
            LocalDate.parse(text.take(10)) to true
        }
    }.getOrNull()

    fun format(date: LocalDate, withYear: Boolean): String =
        if (withYear) date.toString() else "--%02d-%02d".format(java.util.Locale.ROOT, date.monthValue, date.dayOfMonth)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val parsed = remember(initial) { StoredDate.parse(initial) }
    var withYear by remember { mutableStateOf(parsed?.second ?: true) }
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = (parsed?.first ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = 1880..LocalDate.now().year + 10,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    picker.selectedDateMillis?.let {
                        onConfirm(StoredDate.format(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(), withYear))
                    }
                },
                enabled = picker.selectedDateMillis != null,
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) {
        Column {
            DatePicker(state = picker, modifier = Modifier.weight(1f, fill = false))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.fork_include_year), style = MaterialTheme.typography.bodyLarge)
                Box(Modifier.width(16.dp))
                Switch(checked = withYear, onCheckedChange = { withYear = it })
            }
        }
    }
}
