package org.fossify.contacts.fork.ui.home

import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.fossify.contacts.R
import kotlin.math.sign
import org.fossify.commons.R as C

enum class HomeTab { Contacts, Groups }

/** Everything the home screen asks its activity to do. */
interface HomeActions {
    /** [photoKey] names the photo that was tapped, so it can fly to the page. */
    fun openContact(item: ContactItem, photoKey: String)
    fun call(item: ContactItem)
    fun message(item: ContactItem)
    fun createContact()
    fun createGroup()
    fun openGroup(group: GroupItem)
    fun groupOptions(group: GroupItem)
    fun pickFavorites()
    fun orderFavorites(favorites: List<ContactItem>)
    fun textSelected(items: List<ContactItem>)
    fun emailSelected(items: List<ContactItem>)
    fun addToGroup(items: List<ContactItem>)
    fun share(items: List<ContactItem>)
    fun pin(item: ContactItem)
    fun sort()
    fun filter()
    fun settings()
    fun about()
    fun requestPermission()
    fun tabChanged(tab: HomeTab)
}

/** Whether the bar at the bottom is out of the way. Scrolling down hides it, scrolling back up brings it back. */
@Stable
private class BottomBarState {
    var hidden by mutableStateOf(false)
    private var travelled = 0f

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y == 0f) return Offset.Zero
            travelled = if (sign(travelled) == sign(consumed.y)) travelled + consumed.y else consumed.y
            if (travelled < -HideAfter) hidden = true else if (travelled > HideAfter) hidden = false
            return Offset.Zero
        }
    }

    private companion object {
        /** In pixels. A finger that only rests on the list shouldn't move the bar. */
        const val HideAfter = 40f
    }
}

/** [active] is false while a contact page lies over the list, so Back closes that page first. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    state: HomeState,
    tabs: List<HomeTab>,
    initialTab: HomeTab,
    actions: HomeActions,
    onQueryChange: (String) -> Unit,
    onToggleSelect: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onSetFavorite: (Boolean) -> Unit,
    onDelete: () -> Unit,
    active: Boolean = true,
) {
    var chosenTab by rememberSaveable { mutableStateOf(initialTab) }
    // The settings can take a tab away while it is open.
    val tab = if (chosenTab in tabs) chosenTab else HomeTab.Contacts
    var confirmDelete by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val groupsState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val density = LocalDensity.current

    val fabExpanded by remember(tab) {
        derivedStateOf { (if (tab == HomeTab.Contacts) listState else groupsState).firstVisibleItemIndex == 0 }
    }

    BackHandler(enabled = active && state.selecting) { onClearSelection() }
    BackHandler(enabled = active && !state.selecting && state.searching) {
        onQueryChange("")
        focus.clearFocus()
    }

    val selectedItems = remember(state.selected, state.contacts) { state.selectedItems }

    // The bar that slides away
    val bar = remember { BottomBarState() }
    LaunchedEffect(tab, state.searching) { bar.hidden = false }
    val explores = remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
    val hasBar = tabs.size > 1
    val barGone = state.selecting || state.searching || (bar.hidden && !explores)
    val away by animateFloatAsState(if (barGone) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "bottomBar")
    var barHeight by remember { mutableIntStateOf(0) }
    val systemBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = maxOf(if (hasBar) with(density) { barHeight.toDp() } else 0.dp, systemBar) + 88.dp

    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val fastEffects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0),
        modifier = Modifier.nestedScroll(bar.connection),
        topBar = {
            AnimatedContent(
                targetState = state.selecting,
                transitionSpec = { fadeIn(effects) togetherWith fadeOut(fastEffects) },
                label = "topBar",
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            ) { selecting ->
                if (selecting) {
                    SelectionBar(count = state.selected.size, onClose = onClearSelection) {
                        IconButton(onClick = onSelectAll) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = stringResource(C.string.select_all))
                        }
                    }
                } else {
                    SearchTopBar(
                        query = state.query,
                        onQueryChange = onQueryChange,
                        tab = tab,
                        actions = actions,
                    )
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                when {
                    !state.hasPermission -> PermissionState(onGrant = actions::requestPermission)
                    state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                    state.searching -> SearchResults(
                        state = state,
                        actions = actions,
                        onToggleSelect = onToggleSelect,
                    )
                    else -> AnimatedContent(
                        targetState = tab,
                        transitionSpec = {
                            (fadeIn(effects) + slideInVertically(spatial) { it / 24 }) togetherWith fadeOut(fastEffects)
                        },
                        label = "tab",
                    ) { t ->
                        when (t) {
                            HomeTab.Contacts -> ContactsTab(
                                state = state,
                                listState = listState,
                                bottom = bottom,
                                actions = actions,
                                onToggleSelect = onToggleSelect,
                            )
                            HomeTab.Groups -> GroupsTab(
                                groups = state.groups,
                                listState = groupsState,
                                bottom = bottom,
                                actions = actions,
                            )
                        }
                    }
                }
            }

            if (hasBar) {
                ShortNavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { barHeight = it.height }
                        .graphicsLayer { translationY = size.height * away.coerceAtLeast(0f) },
                ) {
                    tabs.forEach { t ->
                        val selected = t == tab
                        ShortNavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (t != tab) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    chosenTab = t
                                    actions.tabChanged(t)
                                }
                            },
                            icon = { Icon(if (t == HomeTab.Contacts) Icons.Rounded.Person else Icons.Rounded.Groups, contentDescription = null) },
                            label = { Text(stringResource(if (t == HomeTab.Contacts) C.string.contacts_tab else C.string.groups_tab)) },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !state.selecting && !state.searching && state.hasPermission && !state.loading,
                enter = scaleIn(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                exit = scaleOut() + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(16.dp)
                    .offset {
                        // It stands on the bar, and comes down with it.
                        val system = systemBar.roundToPx()
                        val standing = if (hasBar) ((barHeight - system) * (1f - away.coerceIn(0f, 1f))).toInt() else 0
                        IntOffset(0, -(system + standing.coerceAtLeast(0)))
                    },
            ) {
                val isGroups = tab == HomeTab.Groups
                val label = stringResource(if (isGroups) R.string.create_group else R.string.fork_create_contact)
                ExtendedFloatingActionButton(
                    onClick = { if (isGroups) actions.createGroup() else actions.createContact() },
                    expanded = fabExpanded,
                    // The button hides its text from screen readers, so the icon has to say it.
                    icon = { Icon(if (isGroups) Icons.Rounded.GroupAdd else Icons.Rounded.PersonAdd, contentDescription = label) },
                    text = { Text(label) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            AnimatedVisibility(
                visible = state.selecting,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 16.dp),
                enter = slideInVertically(spatial) { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                SelectionToolbar(selectedItems, actions, onSetFavorite) { confirmDelete = true }
            }
        }
    }

    if (confirmDelete) {
        val count = state.selected.size
        val entries = selectedItems.sumOf { it.copies.size }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(pluralStringResource(R.plurals.fork_delete_contacts_title, count, count)) },
            text = {
                Text(
                    if (entries > count) {
                        stringResource(R.string.fork_delete_contact_linked_body, entries)
                    } else {
                        stringResource(R.string.fork_delete_contacts_body)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onDelete()
                }) { Text(stringResource(C.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
}

/** What can be done with everyone that is selected. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SelectionToolbar(selected: List<ContactItem>, actions: HomeActions, onSetFavorite: (Boolean) -> Unit, onDelete: () -> Unit) {
    val allFavorite = selected.isNotEmpty() && selected.all { it.starred }
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
    ) {
        ToolbarAction(
            icon = if (allFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            label = stringResource(if (allFavorite) C.string.remove_from_favorites else C.string.add_to_favorites),
            onClick = { onSetFavorite(!allFavorite) },
        )
        ToolbarAction(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.fork_text)) { actions.textSelected(selected) }
        ToolbarAction(Icons.Rounded.Mail, stringResource(C.string.email)) { actions.emailSelected(selected) }
        ToolbarAction(Icons.Rounded.GroupAdd, stringResource(R.string.add_to_group)) { actions.addToGroup(selected) }
        ToolbarAction(Icons.Rounded.Delete, stringResource(C.string.delete), onDelete)
        Box {
            var open by remember { mutableStateOf(false) }
            ToolbarAction(Icons.Rounded.MoreVert, stringResource(R.string.fork_more_options)) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
                MenuItem(Icons.Rounded.Share, stringResource(C.string.share)) { open = false; actions.share(selected) }
                selected.singleOrNull()?.let { item ->
                    MenuItem(Icons.Rounded.AddToHomeScreen, stringResource(R.string.fork_pin)) { open = false; actions.pin(item) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
    }
}

/** A pill search field, like the system apps have. [trailing] shows while nothing is typed. */
@Composable
internal fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val focus = LocalFocusManager.current
    val style = MaterialTheme.typography.bodyLarge
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            if (leading != null) {
                leading()
            } else {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.weight(1f),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.fork_search_contacts),
                                style = style,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        field()
                    }
                },
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = {
                    onQueryChange("")
                    focus.clearFocus()
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.fork_clear_search))
                }
            } else {
                trailing()
            }
        }
    }
}

@Composable
private fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    tab: HomeTab,
    actions: HomeActions,
) {
    var menuOpen by remember { mutableStateOf(false) }
    SearchField(
        query,
        onQueryChange,
        Modifier
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.fork_more_options))
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = MaterialTheme.shapes.large,
            ) {
                if (tab != HomeTab.Groups) {
                    MenuItem(Icons.AutoMirrored.Rounded.Sort, stringResource(C.string.sort_by)) { menuOpen = false; actions.sort() }
                    MenuItem(Icons.Rounded.FilterList, stringResource(C.string.filter)) { menuOpen = false; actions.filter() }
                }
                MenuItem(Icons.Rounded.Settings, stringResource(C.string.settings)) { menuOpen = false; actions.settings() }
                MenuItem(Icons.Rounded.Info, stringResource(C.string.about)) { menuOpen = false; actions.about() }
            }
        }
    }
}

@Composable
internal fun MenuItem(icon: ImageVector, text: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

/** The bar while people are selected: how many, a way out, and what can be done with them. */
@Composable
internal fun SelectionBar(count: Int, onClose: () -> Unit, height: Dp = 72.dp, actions: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp)
            // As high as the bar it takes the place of, so the page below stays put.
            .heightIn(min = height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.fork_clear_selection)) }
        AnimatedContent(targetState = count, label = "count", modifier = Modifier.weight(1f)) { c ->
            Text(
                text = pluralStringResource(R.plurals.fork_selected_count, c, c),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
            )
        }
        actions()
    }
}

@Composable
private fun PermissionState(onGrant: () -> Unit) {
    EmptyState(
        icon = Icons.Rounded.Person,
        title = stringResource(C.string.no_contacts_permission),
        body = stringResource(R.string.fork_permission_body),
        action = stringResource(C.string.grant_permission),
        onAction = onGrant,
    )
}
