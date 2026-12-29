package org.fossify.contacts.fork.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Bottom sheets for a screen, one at a time. Anything with a [Sheets] can put one up, also code
 * outside Compose such as an activity's callbacks, and [SheetHost] draws it.
 */
@Stable
class Sheets {
    internal class Open(val content: @Composable ColumnScope.(SheetControl) -> Unit)

    internal var open by mutableStateOf<Open?>(null)

    fun show(content: @Composable ColumnScope.(sheet: SheetControl) -> Unit) {
        open = Open(content)
    }
}

/** Closes the sheet with its animation, then runs what the choice in it should do. */
fun interface SheetControl {
    fun close(then: () -> Unit)
    fun close() = close {}
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SheetHost(sheets: Sheets) {
    val open = sheets.open ?: return
    key(open) {
        val state = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
        val scope = rememberCoroutineScope()
        val control = SheetControl { then ->
            scope.launch { state.hide() }.invokeOnCompletion {
                if (sheets.open === open) sheets.open = null
                then()
            }
        }
        ModalBottomSheet(
            onDismissRequest = { if (sheets.open === open) sheets.open = null },
            sheetState = state,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            ) {
                open.content(this, control)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLargeEmphasized,
        modifier = modifier
            .padding(start = 8.dp, end = 8.dp, bottom = 16.dp)
            .semantics { heading() },
    )
}

/** The buttons at the bottom of a sheet: leave it, or do what it is for. */
@Composable
fun SheetButtons(confirm: String, onConfirm: () -> Unit, onCancel: () -> Unit, enabled: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) }
        Button(onClick = onConfirm, enabled = enabled) { Text(confirm) }
    }
}

/** One row of a sheet. [selected] is null when the rows are actions and not a choice. */
data class SheetChoice(
    val title: String,
    val supporting: String? = null,
    val icon: ImageVector? = null,
    val selected: Boolean? = null,
    val onClick: () -> Unit,
)

/** A list to pick one thing from. Picking closes the sheet. */
fun Sheets.choose(title: String, choices: List<SheetChoice>) = show { sheet ->
    SheetTitle(title)
    ChoiceRows(choices.map { choice -> choice.copy(onClick = { sheet.close(choice.onClick) }) })
}

/** Asks before doing something that can't be undone. */
fun Sheets.confirm(title: String, body: String, action: String, onConfirm: () -> Unit) = show { sheet ->
    SheetTitle(title)
    Text(body, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 8.dp))
    SheetButtons(action, onConfirm = { sheet.close(onConfirm) }, onCancel = sheet::close)
}

@Composable
fun ChoiceRows(choices: List<SheetChoice>) {
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        choices.forEachIndexed { i, choice ->
            SegmentedRow(
                position = segmentPosition(i, choices.size),
                selected = choice.selected,
                role = if (choice.selected == null) Role.Button else Role.RadioButton,
                onClick = choice.onClick,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                if (choice.icon != null) LeadingIcon(choice.icon)
                RowTexts(choice.title, choice.supporting)
                if (choice.selected == true) Icon(Icons.Rounded.Check, contentDescription = null)
            }
        }
    }
}

/** A row with a tick box, for picking several things. */
@Composable
fun CheckRow(
    position: SegmentPosition,
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    supporting: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Surface(
        shape = animatedSegmentShape(position, active = pressed || checked),
        color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(checked, interaction, ripple(), role = Role.Checkbox, onValueChange = onChange)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            RowTexts(title, supporting)
        }
    }
}
