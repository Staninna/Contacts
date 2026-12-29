package org.fossify.contacts.fork.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

class BigAction(val icon: ImageVector, val label: String, val primary: Boolean = false, val onClick: () -> Unit)

/** The two or three things you do most on a page, as one group: the button you press pushes the others aside. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BigActions(actions: List<BigAction>, modifier: Modifier = Modifier) {
    ButtonGroup(
        overflowIndicator = {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        actions.forEach { action ->
            customItem(
                buttonGroupContent = {
                    val interaction = remember { MutableInteractionSource() }
                    val colors = MaterialTheme.colorScheme
                    Button(
                        onClick = action.onClick,
                        shapes = ButtonDefaults.shapes(),
                        colors = if (action.primary) {
                            ButtonDefaults.buttonColors()
                        } else {
                            ButtonDefaults.buttonColors(containerColor = colors.surfaceContainerLowest, contentColor = colors.onSurface)
                        },
                        interactionSource = interaction,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .animateWidth(interaction)
                            .heightIn(min = 72.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(action.icon, contentDescription = null)
                            Text(action.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                menuContent = {},
            )
        }
    }
}
