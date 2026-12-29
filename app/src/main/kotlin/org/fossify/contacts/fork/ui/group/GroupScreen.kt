package org.fossify.contacts.fork.ui.group

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.fossify.contacts.R
import org.fossify.contacts.fork.ui.common.BigAction
import org.fossify.contacts.fork.ui.common.BigActions
import org.fossify.contacts.fork.ui.common.HeroShape
import org.fossify.contacts.fork.ui.common.SegmentGap
import org.fossify.contacts.fork.ui.common.segmentPosition
import org.fossify.contacts.fork.ui.home.ContactItem
import org.fossify.contacts.fork.ui.home.ContactRow
import org.fossify.contacts.fork.ui.home.GroupFaces
import org.fossify.contacts.fork.ui.home.ListEdge
import org.fossify.contacts.fork.ui.home.MenuItem
import org.fossify.contacts.fork.ui.home.SelectionBar
import org.fossify.commons.R as C

/** What the group page asks its activity to do. */
interface GroupActions {
    fun leave()
    fun openPerson(item: ContactItem, photoKey: String)
    fun textAll()
    fun emailAll()
    fun addPeople()
    fun toggle(item: ContactItem)
    fun clearSelection()
    fun removeSelected()
    fun rename()
    fun deleteGroup()
    fun pickGroupRingtone()
}

/** [active] is false while a contact page lies over this one, so Back closes that page first. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GroupScreen(state: GroupState, actions: GroupActions, active: Boolean = true) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val list = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val selecting = state.selected.isNotEmpty()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val nameGone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val titleAlpha by animateFloatAsState(if (nameGone) 1f else 0f, effects, label = "title")
    BackHandler(enabled = active && selecting, onBack = actions::clearSelection)

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            AnimatedContent(selecting, transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) }, label = "topBar") { on ->
                if (on) {
                    SelectionBar(state.selected.size, onClose = actions::clearSelection, height = 64.dp) {
                        IconButton(onClick = actions::removeSelected) {
                            Icon(Icons.Rounded.PersonRemove, contentDescription = stringResource(R.string.remove_from_group))
                        }
                    }
                } else {
                    TopAppBar(
                        scrollBehavior = scrollBehavior,
                        title = { Text(state.group.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alpha(titleAlpha)) },
                        navigationIcon = {
                            IconButton(onClick = actions::leave) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.fork_back))
                            }
                        },
                        actions = { GroupMenu(state.members.isNotEmpty(), actions) },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    )
                }
            }
        },
        floatingActionButton = {
            if (!selecting && !state.loading) {
                val label = stringResource(R.string.fork_add_people)
                ExtendedFloatingActionButton(
                    onClick = actions::addPeople,
                    expanded = !nameGone,
                    // The button hides its text from screen readers, so the icon has to say it.
                    icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = label) },
                    text = { Text(label) },
                    modifier = Modifier.navigationBarsPadding(),
                )
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@Scaffold
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(start = ListEdge, end = ListEdge, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(SegmentGap),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item(key = "hero") { Hero(state, actions) }
            itemsIndexed(state.members, key = { _, it -> it.id }) { index, item ->
                val photoKey = "row-${item.id}"
                ContactRow(
                    item = item,
                    position = segmentPosition(index, state.members.size),
                    selected = item.id in state.selected,
                    showPhoto = state.showPhotos,
                    photoKey = photoKey,
                    onClick = { if (selecting) actions.toggle(item) else actions.openPerson(item, photoKey) },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        actions.toggle(item)
                    },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(state: GroupState, actions: GroupActions) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(HeroShape)
            .background(colors.primaryContainer)
            .padding(24.dp),
    ) {
        GroupFaces(state.members, 72.dp, colors.primaryContainer, max = 5)
        Text(
            state.group.title,
            style = MaterialTheme.typography.headlineMediumEmphasized,
            color = colors.onPrimaryContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            if (state.members.isEmpty()) {
                stringResource(R.string.fork_group_empty)
            } else {
                pluralStringResource(R.plurals.fork_group_members, state.members.size, state.members.size)
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onPrimaryContainer,
            textAlign = TextAlign.Center,
        )
        if (state.members.isNotEmpty()) {
            BigActions(
                listOf(
                    BigAction(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.fork_text), primary = true, onClick = actions::textAll),
                    BigAction(Icons.Rounded.Mail, stringResource(C.string.email), onClick = actions::emailAll),
                ),
                Modifier.padding(top = 20.dp),
            )
        }
    }
}

@Composable
private fun GroupMenu(hasMembers: Boolean, actions: GroupActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.fork_more_options)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            if (hasMembers) MenuItem(Icons.Rounded.MusicNote, stringResource(R.string.ringtone)) { open = false; actions.pickGroupRingtone() }
            MenuItem(Icons.Rounded.Edit, stringResource(R.string.fork_rename_group)) { open = false; actions.rename() }
            MenuItem(Icons.Rounded.Delete, stringResource(R.string.fork_delete_group)) { open = false; actions.deleteGroup() }
        }
    }
}
