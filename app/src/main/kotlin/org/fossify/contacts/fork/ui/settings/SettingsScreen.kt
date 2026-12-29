package org.fossify.contacts.fork.ui.settings

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.fossify.contacts.R
import org.fossify.contacts.fork.ui.common.LeadingIcon
import org.fossify.contacts.fork.ui.common.RowTexts
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.SegmentedGroup
import org.fossify.contacts.fork.ui.common.SegmentedRow
import org.fossify.contacts.fork.ui.common.animatedSegmentShape
import org.fossify.contacts.fork.ui.common.segmentPosition
import org.fossify.commons.R as C

/** What the settings are now. The texts name the present choice of the rows that open a sheet. */
@Immutable
data class SettingsState(
    val language: String?,
    val useEnglish: Boolean?,
    val showPhotos: Boolean,
    val showNumbers: Boolean,
    val formatNumbers: Boolean,
    val surnameFirst: Boolean,
    val onlyWithNumbers: Boolean,
    val mergeDuplicates: Boolean,
    val groupsTab: Boolean,
    val startTab: String?,
    val onTap: String,
    val saveIn: String,
    val showPrivate: Boolean,
    val confirmCalls: Boolean,
    /** Null on Android versions that can't do it. */
    val autoBackup: Boolean?,
)

/** What the settings screen asks its activity to do. */
interface SettingsActions {
    fun back()
    fun customize()
    fun changeLanguage()
    fun useEnglish(on: Boolean)
    fun showPhotos(on: Boolean)
    fun showNumbers(on: Boolean)
    fun formatNumbers(on: Boolean)
    fun surnameFirst(on: Boolean)
    fun onlyWithNumbers(on: Boolean)
    fun mergeDuplicates(on: Boolean)
    fun groupsTab(on: Boolean)
    fun pickStartTab()
    fun pickOnTap()
    fun pickFields()
    fun pickSaveIn()
    fun showPrivate(on: Boolean)
    fun confirmCalls(on: Boolean)
    fun autoBackup(on: Boolean)
    fun manageBackup()
    fun importFile()
    fun exportFile()
}

/** One row: a switch when [checked] is known, or else something to open. */
private class Setting(
    val icon: ImageVector,
    val title: String,
    val body: String? = null,
    val checked: Boolean? = null,
    val onChange: (Boolean) -> Unit = {},
    val onClick: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(C.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = actions::back) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.fork_back))
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .widthIn(max = 640.dp)
                    .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
            ) {
                Group(
                    stringResource(R.string.fork_settings_list),
                    Setting(Icons.Rounded.AccountCircle, stringResource(R.string.fork_show_photos), checked = state.showPhotos, onChange = actions::showPhotos),
                    Setting(Icons.Rounded.Phone, stringResource(R.string.show_phone_numbers), checked = state.showNumbers, onChange = actions::showNumbers),
                    Setting(Icons.Rounded.Dialpad, stringResource(R.string.format_phone_numbers), checked = state.formatNumbers, onChange = actions::formatNumbers),
                    Setting(Icons.Rounded.Badge, stringResource(C.string.start_name_with_surname), checked = state.surnameFirst, onChange = actions::surnameFirst),
                    Setting(
                        Icons.Rounded.PhoneInTalk, stringResource(R.string.show_only_contacts_with_numbers),
                        checked = state.onlyWithNumbers, onChange = actions::onlyWithNumbers,
                    ),
                    Setting(
                        Icons.AutoMirrored.Rounded.CallMerge, stringResource(R.string.merge_duplicate_contacts), stringResource(R.string.fork_merge_body),
                        state.mergeDuplicates, actions::mergeDuplicates,
                    ),
                )
                Group(
                    stringResource(C.string.main_screen),
                    Setting(Icons.Rounded.Groups, stringResource(R.string.fork_groups_tab), checked = state.groupsTab, onChange = actions::groupsTab),
                    state.startTab?.let { Setting(Icons.Rounded.Home, stringResource(C.string.default_tab_to_open), it, onClick = actions::pickStartTab) },
                    Setting(Icons.Rounded.TouchApp, stringResource(C.string.on_contact_click), state.onTap, onClick = actions::pickOnTap),
                )
                Group(
                    stringResource(R.string.contacts),
                    Setting(Icons.Rounded.PersonAdd, stringResource(R.string.fork_save_new_in), state.saveIn, onClick = actions::pickSaveIn),
                    Setting(Icons.Rounded.Tune, stringResource(R.string.fork_choose_fields), onClick = actions::pickFields),
                    Setting(Icons.Rounded.Call, stringResource(R.string.fork_confirm_calls), checked = state.confirmCalls, onChange = actions::confirmCalls),
                    Setting(
                        Icons.Rounded.VisibilityOff, stringResource(R.string.fork_show_private), stringResource(R.string.fork_show_private_body),
                        state.showPrivate, actions::showPrivate,
                    ),
                )
                Group(
                    stringResource(C.string.backups),
                    state.autoBackup?.let {
                        Setting(Icons.Rounded.Backup, stringResource(R.string.fork_auto_backup), stringResource(R.string.fork_auto_backup_body), it, actions::autoBackup)
                    },
                    if (state.autoBackup == true) {
                        Setting(Icons.Rounded.EditCalendar, stringResource(C.string.manage_automatic_backups), onClick = actions::manageBackup)
                    } else {
                        null
                    },
                    Setting(Icons.Rounded.Upload, stringResource(R.string.export_contacts), stringResource(R.string.fork_export_body), onClick = actions::exportFile),
                    Setting(Icons.Rounded.Download, stringResource(R.string.import_contacts), stringResource(R.string.fork_import_body), onClick = actions::importFile),
                )
                Group(
                    stringResource(C.string.general_settings),
                    // Upstream's own screens, such as About, still follow these colors.
                    Setting(Icons.Rounded.Palette, stringResource(C.string.customize_colors), stringResource(R.string.fork_customize_body), onClick = actions::customize),
                    state.language?.let { Setting(Icons.Rounded.Language, stringResource(C.string.language), it, onClick = actions::changeLanguage) },
                    state.useEnglish?.let {
                        Setting(Icons.Rounded.Language, stringResource(C.string.use_english_language), checked = it, onChange = actions::useEnglish)
                    },
                )
            }
        }
    }
}

@Composable
private fun Group(title: String, vararg settings: Setting?) {
    val rows = settings.filterNotNull()
    SegmentedGroup(title) {
        rows.forEachIndexed { i, setting ->
            val position = segmentPosition(i, rows.size)
            if (setting.checked == null) {
                SegmentedRow(position, onClick = setting.onClick) {
                    LeadingIcon(setting.icon)
                    RowTexts(setting.title, setting.body, maxLines = 4)
                }
            } else {
                SwitchRow(position, setting, setting.checked)
            }
        }
    }
}

/** The whole row turns the switch, and a screen reader reads it as one. */
@Composable
private fun SwitchRow(position: SegmentPosition, setting: Setting, checked: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    Surface(shape = animatedSegmentShape(position, active = pressed), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(checked, interaction, ripple(), role = Role.Switch) {
                    haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                    setting.onChange(it)
                }
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LeadingIcon(setting.icon)
            RowTexts(setting.title, setting.body, maxLines = 4)
            Switch(
                checked = checked,
                onCheckedChange = null,
                interactionSource = interaction,
                thumbContent = if (checked) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
    }
}
