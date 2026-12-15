package com.pocketsteward.app.ui.browser

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pocketsteward.app.PocketStewardApplication
import com.pocketsteward.app.R
import com.pocketsteward.app.browser.BrowserItem
import com.pocketsteward.app.browser.BrowserLogic
import com.pocketsteward.app.data.settings.PinnedFolder
import com.pocketsteward.app.browser.BrowserSort
import com.pocketsteward.app.browser.ClipMode
import com.pocketsteward.app.browser.SortKey
import com.pocketsteward.app.plan.PlannedOperation
import com.pocketsteward.app.storage.FileRef
import com.pocketsteward.app.storage.rawValue
import com.pocketsteward.app.ui.components.FileKind
import com.pocketsteward.app.ui.components.FileVisual
import com.pocketsteward.app.ui.scan.formatBytes
import com.pocketsteward.app.ui.scan.openDirectFile
import com.pocketsteward.app.ui.scan.operationSummary
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Set when another app asked Pocket Steward to pick a file. */
data class PickRequest(val mimeTypes: List<String>, val multiple: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    pick: PickRequest? = null,
    onPicked: (List<BrowserItem>) -> Unit = {},
    onCancelPick: () -> Unit = {},
) {
    val context = LocalContext.current
    val container = (context.applicationContext as PocketStewardApplication).container
    val vm: BrowserViewModel = viewModel(factory = viewModelFactory { initializer { BrowserViewModel(container) } })
    val s by vm.state.collectAsState()
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }

    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<BrowserItem?>(null) }
    var newFolderOpen by remember { mutableStateOf(false) }
    var detailsTarget by remember { mutableStateOf<BrowserItem?>(null) }
    var menuTarget by remember { mutableStateOf<BrowserItem?>(null) }
    var zipTarget by remember { mutableStateOf<List<BrowserItem>?>(null) }
    var searchHere by rememberSaveable { mutableStateOf(true) }
    // The folder a search can be limited to: the one on screen, or the one the current results came from.
    val searchScope: Pair<FileRef, String>? = when (val loc = s.location) {
        is BrowserLocation.Folder -> loc.ref to (s.crumbs.lastOrNull()?.name ?: loc.ref.displayName())
        is BrowserLocation.Search -> loc.within?.let { it to (loc.withinName ?: it.displayName()) }
        else -> null
    }
    var pickPicked by remember { mutableStateOf<Map<String, BrowserItem>>(emptyMap()) }
    val pickSelection = pickPicked.keys

    BackHandler(enabled = s.inSelection || s.location != BrowserLocation.Home || searching) {
        if (searching) searching = false else vm.back()
    }

    LaunchedEffect(s.outcome) {
        val outcome = s.outcome ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            message = outcome.message,
            actionLabel = if (outcome.canUndo) "Undo" else null,
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) vm.undo(outcome) else vm.dismissOutcome()
    }
    LaunchedEffect(s.message) {
        val msg = s.message?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (s.items.isEmpty() && s.contentHits.isEmpty() && s.location !is BrowserLocation.Home) return@LaunchedEffect
        snackbar.showSnackbar(msg, withDismissAction = true)
        vm.dismissMessage()
    }

    val visibleItems = if (pick == null) s.items else s.items.filter { it.isDirectory || matchesPick(it, pick.mimeTypes) }
    val visibleHits = if (pick == null) s.contentHits else s.contentHits.filter { matchesPick(it.item, pick.mimeTypes) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            when {
                s.inSelection && pick == null -> SelectionTopBar(
                    count = s.selection.size,
                    onClose = vm::clearSelection,
                    onSelectAll = vm::selectAll,
                )
                searching -> SearchTopBar(
                    query = query,
                    onQuery = { query = it },
                    onSubmit = {
                        val scope = searchScope?.takeIf { searchHere }
                        vm.search(query, scope?.first, scope?.second)
                        searching = false
                    },
                    onClose = { searching = false },
                )
                else -> MainTopBar(
                    s = s,
                    pick = pick,
                    onBack = { if (!vm.back() && pick != null) onCancelPick() },
                    onSearch = { searching = true },
                    onSort = vm::setSort,
                    onToggleHidden = vm::toggleHidden,
                    onToggleGrid = vm::toggleGrid,
                    onProtect = vm::protectCurrentFolder,
                    onTogglePin = { s.currentFolder?.let { vm.togglePin(it, s.crumbs.lastOrNull()?.name ?: it.displayName()) } },
                    onCancelPick = onCancelPick,
                )
            }
        },
        bottomBar = {
            when {
                pick != null && pick.multiple && pickPicked.isNotEmpty() -> ActionBar {
                    Button(onClick = { onPicked(pickPicked.values.toList()) }) {
                        Text("Select ${pickPicked.size}")
                    }
                }
                pick != null -> Unit
                s.inSelection -> SelectionActions(
                    s = s,
                    onShare = { shareItems(context, s.selectedItems) },
                    onMove = { vm.chooseDestination(ClipMode.MOVE, s.selectedItems) },
                    onCopy = { vm.chooseDestination(ClipMode.COPY, s.selectedItems) },
                    onRename = { renameTarget = s.selectedItems.singleOrNull() },
                    onZip = { zipTarget = s.selectedItems },
                    onTrash = vm::trashSelected,
                    onDetails = { detailsTarget = s.selectedItems.singleOrNull() },
                )
                s.clipboard != null -> ClipboardBar(
                    clipboard = s.clipboard!!,
                    canPaste = s.currentFolder != null,
                    onPaste = vm::paste,
                    onCancel = vm::clearClipboard,
                )
            }
        },
        floatingActionButton = {
            if (pick == null && s.currentFolder != null && !s.inSelection && s.clipboard == null) {
                FloatingActionButton(onClick = { newFolderOpen = true }) {
                    Icon(Icons.Default.Add, contentDescription = "New folder")
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            s.working?.let {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (searching && searchScope != null) {
                SearchScopeRow(
                    folderName = searchScope.second,
                    here = searchHere,
                    onHere = { searchHere = it },
                )
            }
            when {
                !s.ready -> Box(Modifier.fillMaxSize())
                s.noAccess -> Centered("Pocket Steward needs storage access to show your files. Grant it in Settings.")
                s.location == BrowserLocation.Home -> BrowserHome(
                    s = s,
                    picking = pick != null,
                    onSearch = { searching = true },
                    onCategory = vm::openCategory,
                    onRoot = vm::openRoot,
                    onFolder = { ref, name -> vm.openFolder(ref, name) },
                    onVolume = vm::openVolume,
                    onPinned = vm::openPinned,
                    onUnpin = vm::unpin,
                )
                else -> Column(Modifier.fillMaxSize()) {
                    if (s.location is BrowserLocation.Folder) Crumbs(s.crumbs, vm::openCrumb)
                    PullToRefreshBox(
                        isRefreshing = s.loading && s.items.isNotEmpty(),
                        onRefresh = vm::reload,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        ItemsPane(
                            s = s.copy(contentHits = visibleHits),
                            items = visibleItems,
                            pickSelection = pickSelection,
                            onOpen = { item ->
                                when {
                                    s.inSelection && pick == null -> vm.toggleSelected(item)
                                    item.isDirectory -> vm.openFolder(item.ref, item.name)
                                    pick != null && pick.multiple -> pickPicked =
                                        if (item.key in pickPicked) pickPicked - item.key else pickPicked + (item.key to item)
                                    pick != null -> onPicked(listOf(item))
                                    // A zip opens its actions, with "Unpack here" on top.
                                    isZip(item) -> menuTarget = item
                                    else -> openItem(context, item)
                                }
                            },
                            onMenu = if (pick == null) { item -> menuTarget = item } else null,
                            onMore = vm::showMoreResults,
                            onLongPress = { item ->
                                if (pick == null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    vm.toggleSelected(item)
                                }
                            },
                            onShowInFolder = vm::showInFolder,
                        )
                    }
                }
            }
        }
    }

    s.pending?.let { pending ->
        ConfirmSheet(
            pending = pending,
            onRun = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                vm.confirmPending()
            },
            onCancel = vm::dismissPending,
        )
    }
    renameTarget?.let { item ->
        NameDialog(
            title = "Rename",
            initial = item.name,
            confirm = "Rename",
            onConfirm = { name ->
                renameTarget = null
                vm.rename(item, name)
            },
            onDismiss = { renameTarget = null },
        )
    }
    if (newFolderOpen) {
        NameDialog(
            title = "New folder",
            initial = "",
            confirm = "Create",
            onConfirm = { name ->
                newFolderOpen = false
                vm.newFolder(name)
            },
            onDismiss = { newFolderOpen = false },
        )
    }
    detailsTarget?.let { item ->
        LaunchedEffect(item.key) { if (item.isDirectory) vm.measureFolder(item) }
        DetailsDialog(item, s.folderSize?.takeIf { it.key == item.key }) {
            detailsTarget = null
            vm.clearFolderSize()
        }
    }
    menuTarget?.let { item ->
        ItemActionsSheet(
            item = item,
            pinned = item.isDirectory && s.isPinned(item.ref),
            showLocation = s.location !is BrowserLocation.Folder,
            canZip = s.mode == com.pocketsteward.app.storage.StorageAccessMode.DIRECT,
            onDismiss = { menuTarget = null },
            onAction = { action ->
                menuTarget = null
                when (action) {
                    ItemAction.OPEN -> if (item.isDirectory) vm.openFolder(item.ref, item.name) else openItem(context, item)
                    ItemAction.OPEN_WITH -> openItem(context, item, chooser = true)
                    ItemAction.UNZIP -> vm.unzip(item)
                    ItemAction.SHARE -> shareItems(context, listOf(item))
                    ItemAction.MOVE -> vm.chooseDestination(ClipMode.MOVE, listOf(item))
                    ItemAction.COPY -> vm.chooseDestination(ClipMode.COPY, listOf(item))
                    ItemAction.RENAME -> renameTarget = item
                    ItemAction.ZIP -> zipTarget = listOf(item)
                    ItemAction.PIN -> vm.togglePin(item.ref, item.name)
                    ItemAction.SHOW_IN_FOLDER -> vm.showInFolder(item)
                    ItemAction.SELECT -> vm.toggleSelected(item)
                    ItemAction.DETAILS -> detailsTarget = item
                    ItemAction.TRASH -> vm.trash(listOf(item))
                }
            },
        )
    }
    zipTarget?.let { items ->
        NameDialog(
            title = if (items.size == 1) "Zip ${items.single().name}" else "Zip ${items.size} items",
            initial = if (items.size == 1) items.single().name.substringBeforeLast('.').ifBlank { items.single().name } else "Archive",
            confirm = "Zip",
            suffix = ".zip",
            onConfirm = { name ->
                zipTarget = null
                vm.zip(items, name)
            },
            onDismiss = { zipTarget = null },
        )
    }
    s.destination?.let { d ->
        DestinationSheet(
            d = d,
            s = s,
            onOpen = vm::destinationOpen,
            onCrumb = vm::destinationCrumb,
            onUp = vm::destinationUp,
            onConfirm = { vm.destinationConfirm() },
            onConfirmNewFolder = { name -> vm.destinationConfirm(name) },
            onBrowseInstead = vm::destinationBrowseInstead,
            onDismiss = vm::dismissDestination,
        )
    }
}

private fun isZip(item: BrowserItem): Boolean = !item.isDirectory && BrowserLogic.extensionOf(item.name) == "zip"

// ---- Top bars ---------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainTopBar(
    s: BrowserUiState,
    pick: PickRequest?,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onSort: (BrowserSort) -> Unit,
    onToggleHidden: () -> Unit,
    onToggleGrid: () -> Unit,
    onProtect: () -> Unit,
    onTogglePin: () -> Unit,
    onCancelPick: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val title = when (val loc = s.location) {
        BrowserLocation.Home -> if (pick != null) "Choose a file" else "Files"
        is BrowserLocation.Folder -> s.crumbs.lastOrNull()?.name ?: "Folder"
        is BrowserLocation.Category -> loc.category.label
        is BrowserLocation.Search -> "“${loc.query}”" + (loc.withinName?.let { " in $it" } ?: "")
    }
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (s.location != BrowserLocation.Home) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            } else if (pick != null) {
                IconButton(onClick = onCancelPick) { Icon(Icons.Default.Close, contentDescription = "Cancel") }
            }
        },
        actions = {
            IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = "Search files") }
            if (s.location != BrowserLocation.Home) {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    SortKey.entries.forEach { key ->
                        val active = s.sort.key == key
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Sort by ${key.label}" + when {
                                        !active -> ""
                                        s.sort.descending -> "  ↓"
                                        else -> "  ↑"
                                    },
                                )
                            },
                            onClick = {
                                menu = false
                                onSort(if (active) s.sort.copy(descending = !s.sort.descending) else BrowserSort(key, key == SortKey.MODIFIED || key == SortKey.SIZE))
                            },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(if (s.grid) "Show as list" else "Show as grid") }, onClick = { menu = false; onToggleGrid() })
                    DropdownMenuItem(text = { Text(if (s.showHidden) "Hide hidden files" else "Show hidden files") }, onClick = { menu = false; onToggleHidden() })
                    if (pick == null && s.currentFolder != null) {
                        val pinnedNow = s.currentFolder?.let(s::isPinned) == true
                        DropdownMenuItem(
                            text = { Text(if (pinnedNow) "Unpin this folder" else "Pin this folder") },
                            onClick = { menu = false; onTogglePin() },
                        )
                        DropdownMenuItem(text = { Text("Protect this folder") }, onClick = { menu = false; onProtect() })
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(count: Int, onClose: () -> Unit, onSelectAll: () -> Unit) {
    TopAppBar(
        title = { Text("$count selected") },
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Clear selection") } },
        actions = { TextButton(onClick = onSelectAll) { Text("Select all") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(query: String, onQuery: (String) -> Unit, onSubmit: () -> Unit, onClose: () -> Unit) {
    TopAppBar(
        title = {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text("File names or words inside files") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSubmit() }),
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            )
        },
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close search") } },
    )
}

// ---- Home -------------------------------------------------------------------

@Composable
private fun BrowserHome(
    s: BrowserUiState,
    picking: Boolean,
    onSearch: () -> Unit,
    onCategory: (BrowserCategory) -> Unit,
    onRoot: () -> Unit,
    onFolder: (FileRef, String) -> Unit,
    onVolume: (VolumeInfo) -> Unit,
    onPinned: (PinnedFolder) -> Unit,
    onUnpin: (PinnedFolder) -> Unit,
) {
    val home = s.home
    var editingPins by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                onClick = onSearch,
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Text(
                        "Search names and contents",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        item {
            Card(onClick = onRoot, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_notification), contentDescription = null, modifier = Modifier.size(28.dp))
                        Text(
                            if (s.mode == com.pocketsteward.app.storage.StorageAccessMode.SAF) "Granted folder" else "Internal storage",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                    val total = home?.totalBytes
                    val free = home?.freeBytes
                    if (total != null && free != null && total > 0) {
                        LinearProgressIndicator(
                            progress = { ((total - free).toFloat() / total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        )
                        Text(
                            "${formatBytes(total - free)} used of ${formatBytes(total)} · ${formatBytes(free)} free",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        items(home?.volumes.orEmpty(), key = { "v:" + it.ref.rawValue() }) { volume ->
            Card(onClick = { onVolume(volume) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(BrowserIcons.Drive, contentDescription = null, modifier = Modifier.size(28.dp))
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(volume.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (volume.readOnly) {
                                Text(
                                    "Read only: you can open and copy from it, not change it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    val total = volume.totalBytes
                    val free = volume.freeBytes
                    if (total != null && free != null && total > 0) {
                        LinearProgressIndicator(
                            progress = { ((total - free).toFloat() / total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        )
                        Text(
                            "${formatBytes(total - free)} used of ${formatBytes(total)} · ${formatBytes(free)} free",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
        if (s.pinned.isNotEmpty()) {
            item(key = "pinned") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Pinned",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).semantics { heading() },
                        )
                        if (!picking) {
                            TextButton(onClick = { editingPins = !editingPins }) { Text(if (editingPins) "Done" else "Edit") }
                        }
                    }
                    PinnedChips(
                        pins = s.pinned,
                        editing = editingPins && !picking,
                        onOpen = onPinned,
                        onRemove = onUnpin,
                    )
                }
            }
        }
        val shortcuts = home?.shortcuts.orEmpty()
        if (shortcuts.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(shortcuts) { (ref, label) ->
                        OutlinedButton(onClick = { onFolder(ref, (ref as FileRef.Direct).absolutePath.substringAfterLast('/')) }) { Text(label) }
                    }
                }
            }
        }
        item { Text("Categories", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() }) }
        val stats = home?.stats.orEmpty()
        val tiles = BrowserCategory.entries
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 720.dp) 3 else 2
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tiles.chunked(columns).forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowTiles.forEach { cat ->
                                val stat = stats.firstOrNull { it.category == cat }
                                Card(onClick = { onCategory(cat) }, modifier = Modifier.weight(1f)) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        FileVisual(
                                            name = categorySample(cat),
                                            location = null,
                                            isDirectory = cat == BrowserCategory.RECENT,
                                            size = 36.dp,
                                        )
                                        Column(Modifier.padding(start = 12.dp)) {
                                            Text(cat.label, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                when {
                                                    cat == BrowserCategory.RECENT -> "Newest first"
                                                    stat == null -> "…"
                                                    else -> "${"%,d".format(stat.files)} · ${formatBytes(stat.bytes)}"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(columns - rowTiles.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (home != null && !home.libraryReady) {
            item {
                Text(
                    "Your file library is still being built in the background. Categories and search fill in as it finishes; folders are always live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinnedChips(
    pins: List<PinnedFolder>,
    editing: Boolean,
    onOpen: (PinnedFolder) -> Unit,
    onRemove: (PinnedFolder) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pins.forEach { pin ->
            AssistChip(
                onClick = { if (editing) onRemove(pin) else onOpen(pin) },
                label = { Text(pin.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) },
                leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = if (editing) {
                    { Icon(Icons.Default.Close, contentDescription = "Unpin ${pin.name}", modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
            )
        }
    }
}

/** "This folder" or "Everywhere", shown under the search box when the search began inside a folder. */
@Composable
private fun SearchScopeRow(folderName: String, here: Boolean, onHere: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = here,
            onClick = { onHere(true) },
            label = { Text("In $folderName", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp)) },
        )
        FilterChip(selected = !here, onClick = { onHere(false) }, label = { Text("Everywhere") })
    }
}

private fun categorySample(cat: BrowserCategory): String = when (cat) {
    BrowserCategory.IMAGES -> "a.jpg"
    BrowserCategory.VIDEOS -> "a.mp4"
    BrowserCategory.AUDIO -> "a.mp3"
    BrowserCategory.DOCUMENTS -> "a.pdf"
    BrowserCategory.APPS -> "a.apk"
    BrowserCategory.ARCHIVES -> "a.zip"
    BrowserCategory.RECENT -> "Recent"
}

// ---- Listing ----------------------------------------------------------------

@Composable
private fun Crumbs(crumbs: List<Crumb>, onOpen: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        itemsIndexed(crumbs) { i, crumb ->
            val last = i == crumbs.lastIndex
            TextButton(onClick = { onOpen(i) }, enabled = !last) {
                Text(
                    crumb.name,
                    maxLines = 1,
                    color = if (last) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                )
            }
            if (!last) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ItemsPane(
    s: BrowserUiState,
    items: List<BrowserItem>,
    pickSelection: Set<String>,
    onOpen: (BrowserItem) -> Unit,
    onMenu: ((BrowserItem) -> Unit)?,
    onMore: () -> Unit,
    onLongPress: (BrowserItem) -> Unit,
    onShowInFolder: (BrowserItem) -> Unit,
) {
    val mixed = s.location !is BrowserLocation.Folder
    if (items.isEmpty() && s.contentHits.isEmpty()) {
        if (s.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            Centered(s.message?.takeIf { it.isNotBlank() } ?: "Nothing here.")
        }
        return
    }
    if (s.grid && !mixed) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(items, key = { it.key }) { item ->
                GridCell(
                    item = item,
                    selected = item.key in s.selection || item.key in pickSelection,
                    onOpen = onOpen,
                    onLongPress = onLongPress,
                    onMenu = onMenu.takeIf { !s.inSelection && pickSelection.isEmpty() },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        if (s.location is BrowserLocation.Search && items.isNotEmpty()) {
            item(key = "h-names") { SectionLabel("Names") }
        }
        items(items, key = { it.key }) { item ->
            ItemRow(
                item = item,
                selectionMode = s.inSelection || pickSelection.isNotEmpty(),
                selected = item.key in s.selection || item.key in pickSelection,
                showLocation = mixed,
                onOpen = onOpen,
                onMenu = onMenu,
                onLongPress = onLongPress,
                onShowInFolder = onShowInFolder,
                modifier = Modifier.animateItem(),
            )
        }
        if (s.location is BrowserLocation.Search && s.moreResults) {
            item(key = "more") {
                OutlinedButton(
                    onClick = onMore,
                    enabled = !s.loading,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp),
                ) { Text(if (s.loading) "Looking…" else "Show more results") }
            }
        }
        if (s.contentHits.isNotEmpty()) {
            item(key = "h-inside") { SectionLabel("Inside files") }
            items(s.contentHits, key = { "c:" + it.item.key }) { hit ->
                ContentHitRow(hit, onOpen = { onOpen(hit.item) }, onShowInFolder = { onShowInFolder(hit.item) })
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemRow(
    item: BrowserItem,
    selectionMode: Boolean,
    selected: Boolean,
    showLocation: Boolean,
    onOpen: (BrowserItem) -> Unit,
    onMenu: ((BrowserItem) -> Unit)?,
    onLongPress: (BrowserItem) -> Unit,
    onShowInFolder: (BrowserItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    val detail = itemDetail(item, showLocation)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)
            .combinedClickable(
                onClick = { onOpen(item) },
                onLongClick = { onLongPress(item) },
                onLongClickLabel = "Select",
            )
            .padding(start = 16.dp, end = if (selectionMode) 16.dp else 4.dp, top = 10.dp, bottom = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = (if (item.isDirectory) "Folder " else "") + item.name + ", " + detail
                if (selectionMode) stateDescription = if (selected) "Selected" else "Not selected"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FileVisual(name = item.name, location = item.ref.rawValue(), mimeType = item.mimeType, isDirectory = item.isDirectory)
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selectionMode) {
            Checkbox(checked = selected, onCheckedChange = { onOpen(item) })
        } else if (onMenu != null) {
            IconButton(onClick = { onMenu(item) }) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Actions for ${item.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (showLocation) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Options for ${item.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Show in folder") }, onClick = { menu = false; onShowInFolder(item) })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridCell(
    item: BrowserItem,
    selected: Boolean,
    onOpen: (BrowserItem) -> Unit,
    onLongPress: (BrowserItem) -> Unit,
    onMenu: ((BrowserItem) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.padding(4.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    RoundedCornerShape(12.dp),
                )
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = { onOpen(item) }, onLongClick = { onLongPress(item) }, onLongClickLabel = "Select")
                .padding(6.dp)
                .semantics(mergeDescendants = true) { contentDescription = (if (item.isDirectory) "Folder " else "") + item.name },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FileVisual(name = item.name, location = item.ref.rawValue(), mimeType = item.mimeType, isDirectory = item.isDirectory, size = 88.dp)
            Text(
                item.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp).width(96.dp),
            )
        }
        if (onMenu != null) {
            // Sits over the picture's corner on a soft disc so it reads on any thumbnail.
            IconButton(onClick = { onMenu(item) }, modifier = Modifier.align(Alignment.TopEnd)) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                    modifier = Modifier.size(30.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Actions for ${item.name}",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContentHitRow(hit: ContentHit, onOpen: () -> Unit, onShowInFolder: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickableCompat(onOpen)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FileVisual(name = hit.item.name, location = hit.item.ref.rawValue())
        Column(Modifier.weight(1f)) {
            Text(hit.item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (hit.page?.let { "Page $it · " } ?: "") + hit.snippet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onShowInFolder, contentPadding = PaddingValues(0.dp)) { Text("Show in folder") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = this.combinedClickable(onClick = onClick)

private fun itemDetail(item: BrowserItem, showLocation: Boolean): String {
    val parts = mutableListOf<String>()
    if (item.isDirectory) {
        item.childCount?.let { parts += if (it == 1) "1 item" else "$it items" } ?: parts.add("Folder")
    } else {
        parts += formatBytes(item.sizeBytes)
    }
    item.modifiedAt?.let { parts += DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
    if (showLocation) item.parentRef?.let { parts += it.displayName() }
    return parts.joinToString(" · ")
}

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---- Bottom bars ------------------------------------------------------------

@Composable
private fun ActionBar(
    scrollable: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        val base = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
        Row(
            modifier = if (scrollable) base.horizontalScroll(rememberScrollState()) else base,
            horizontalArrangement = if (scrollable) {
                Arrangement.spacedBy(4.dp)
            } else {
                Arrangement.spacedBy(8.dp)
            },
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BarAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
        colors = if (danger) {
            ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
        } else {
            ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
        },
        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Five evenly spaced actions, so nothing scrolls off the edge of the cover
 * screen. The less common ones sit behind "More".
 */
@Composable
private fun SelectionActions(
    s: BrowserUiState,
    onShare: () -> Unit,
    onMove: () -> Unit,
    onCopy: () -> Unit,
    onRename: () -> Unit,
    onZip: () -> Unit,
    onTrash: () -> Unit,
    onDetails: () -> Unit,
) {
    val single = s.selection.size == 1
    val anyFolder = s.selectedItems.any { it.isDirectory }
    val canZip = s.mode == com.pocketsteward.app.storage.StorageAccessMode.DIRECT
    var more by remember { mutableStateOf(false) }
    ActionBar {
        BarAction("Move to", BrowserIcons.MoveTo, onMove)
        BarAction("Copy to", BrowserIcons.Copy, onCopy)
        BarAction("Share", Icons.Default.Share, onShare, enabled = !anyFolder)
        BarAction("Trash", Icons.Default.Delete, onTrash, danger = true)
        BarAction("More", Icons.Default.MoreVert, { more = true })
    }
    if (more) {
        val n = s.selection.size
        ActionsSheet(
            title = if (single) s.selectedItems.firstOrNull()?.name.orEmpty() else "$n items selected",
            onDismiss = { more = false },
        ) {
            if (single) SheetRow("Rename", Icons.Default.Edit) { more = false; onRename() }
            if (canZip) SheetRow(if (single) "Zip" else "Zip $n items into one file", BrowserIcons.Zip) { more = false; onZip() }
            if (single) SheetRow("Details", Icons.Default.Info) { more = false; onDetails() }
        }
    }
}

@Composable
private fun ClipboardBar(clipboard: com.pocketsteward.app.browser.Clipboard, canPaste: Boolean, onPaste: () -> Unit, onCancel: () -> Unit) {
    val n = clipboard.items.size
    val what = if (n == 1) clipboard.items.single().name else "$n items"
    ActionBar {
        Text(
            if (canPaste) "Go to a folder, then paste" else "Open a folder to paste into",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f).padding(start = 8.dp),
            maxLines = 2,
        )
        TextButton(onClick = onCancel) { Text("Cancel") }
        Button(onClick = onPaste, enabled = canPaste) {
            Text(if (clipboard.mode == ClipMode.MOVE) "Move $what here" else "Copy $what here", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- Sheets and dialogs -----------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmSheet(pending: PendingPlan, onRun: () -> Unit, onCancel: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = pending.accepted.size > 6)
    val trashes = pending.accepted.count { it is PlannedOperation.Trash }
    ModalBottomSheet(onDismissRequest = onCancel, sheetState = sheet) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Text(pending.goal, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(
                    buildString {
                        append(if (pending.accepted.size == 1) "1 change" else "${pending.accepted.size} changes")
                        if (pending.rejected.isNotEmpty()) append(" · ${pending.rejected.size} not possible")
                        append(" · undoable from Tasks")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                )
            }
            items(pending.notes) { note ->
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(pending.accepted.take(300)) { op ->
                val trash = op is PlannedOperation.Trash
                Text(
                    operationSummary(op),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (trash) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (pending.accepted.size > 300) {
                item { Text("…and ${pending.accepted.size - 300} more", style = MaterialTheme.typography.bodySmall) }
            }
            if (pending.rejected.isNotEmpty()) {
                item { Text("Not possible", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp)) }
                items(pending.rejected.take(50)) { r ->
                    Text(
                        "${operationSummary(r.operation)}: ${r.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                ) {
                    OutlinedButton(onClick = onCancel) { Text("Cancel") }
                    Button(
                        onClick = onRun,
                        enabled = pending.accepted.isNotEmpty(),
                        colors = if (trashes > 0) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                    ) {
                        Text(if (trashes > 0 && trashes == pending.accepted.size) "Move to Trash" else "Run")
                    }
                }
            }
        }
    }
}

/** A bottom sheet of large, plainly labelled rows. Used for one item's actions and for "More". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionsSheet(
    title: String,
    onDismiss: () -> Unit,
    header: (@Composable () -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            if (header != null) {
                header()
            } else {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                )
            }
            content()
        }
    }
}

@Composable
private fun SheetRow(
    label: String,
    icon: ImageVector,
    detail: String? = null,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick, role = Role.Button)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) tint else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** One of the four big buttons across the top of an item's sheet. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.QuickTile(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.weight(1f).heightIn(min = 72.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            Icon(icon, contentDescription = null, tint = tint)
            Text(label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private enum class ItemAction { OPEN, OPEN_WITH, UNZIP, SHARE, MOVE, COPY, RENAME, ZIP, PIN, SHOW_IN_FOLDER, SELECT, DETAILS, TRASH }

/** Everything you can do with one file or folder, opened from the three dots on its row. */
@Composable
private fun ItemActionsSheet(
    item: BrowserItem,
    pinned: Boolean,
    showLocation: Boolean,
    canZip: Boolean,
    onDismiss: () -> Unit,
    onAction: (ItemAction) -> Unit,
) {
    val zipFile = isZip(item)
    ActionsSheet(
        title = item.name,
        onDismiss = onDismiss,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FileVisual(name = item.name, location = item.ref.rawValue(), mimeType = item.mimeType, isDirectory = item.isDirectory, size = 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        itemDetail(item, showLocation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickTile("Move to", BrowserIcons.MoveTo) { onAction(ItemAction.MOVE) }
            QuickTile("Copy to", BrowserIcons.Copy) { onAction(ItemAction.COPY) }
            QuickTile("Share", Icons.Default.Share, enabled = !item.isDirectory) { onAction(ItemAction.SHARE) }
            QuickTile("Rename", Icons.Default.Edit) { onAction(ItemAction.RENAME) }
        }
        if (zipFile && canZip) {
            SheetRow("Unpack here", BrowserIcons.Unzip, detail = "Makes a folder beside it with everything inside") { onAction(ItemAction.UNZIP) }
        }
        if (item.isDirectory) {
            SheetRow("Open", Icons.AutoMirrored.Filled.ArrowForward) { onAction(ItemAction.OPEN) }
            SheetRow(if (pinned) "Unpin from Files home" else "Pin to Files home", Icons.Default.Star) { onAction(ItemAction.PIN) }
        } else {
            if (zipFile) SheetRow("Open", Icons.AutoMirrored.Filled.ArrowForward) { onAction(ItemAction.OPEN) }
            SheetRow("Open with…", Icons.AutoMirrored.Filled.ExitToApp, detail = "Pick which app opens it") { onAction(ItemAction.OPEN_WITH) }
        }
        if (canZip && !zipFile) SheetRow("Zip", BrowserIcons.Zip) { onAction(ItemAction.ZIP) }
        if (showLocation) SheetRow("Show in folder", Icons.Default.Place) { onAction(ItemAction.SHOW_IN_FOLDER) }
        SheetRow("Select", Icons.Default.Check, detail = "Then tap more to act on several at once") { onAction(ItemAction.SELECT) }
        SheetRow("Details", Icons.Default.Info) { onAction(ItemAction.DETAILS) }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        SheetRow("Move to Trash", Icons.Default.Delete, danger = true) { onAction(ItemAction.TRASH) }
    }
}

/**
 * The "Move to" / "Copy to" folder list. The confirm button is pinned to the
 * bottom edge, under the thumb, and the list scrolls above it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DestinationSheet(
    d: DestinationPicker,
    s: BrowserUiState,
    onOpen: (FileRef, String) -> Unit,
    onCrumb: (Int) -> Unit,
    onUp: () -> Boolean,
    onConfirm: () -> Unit,
    onConfirmNewFolder: (String) -> Unit,
    onBrowseInstead: () -> Unit,
    onDismiss: () -> Unit,
) {
    var naming by remember { mutableStateOf(false) }
    val verb = if (d.mode == ClipMode.MOVE) "Move" else "Copy"
    val what = if (d.items.size == 1) d.items.single().name else "${d.items.size} items"
    val here = d.crumbs.lastOrNull()?.name ?: d.folder.displayName()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        BackHandler(enabled = d.crumbs.size > 1) { onUp() }
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f).navigationBarsPadding()) {
            Text(
                "$verb $what to…",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
            )
            // Jump straight to a known place instead of walking there.
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                s.rootRef?.let { root ->
                    item(key = "root") {
                        AssistChip(
                            onClick = { onOpen(root, if (s.mode == com.pocketsteward.app.storage.StorageAccessMode.SAF) "Granted folder" else "Internal storage") },
                            label = { Text(if (s.mode == com.pocketsteward.app.storage.StorageAccessMode.SAF) "Granted folder" else "Internal storage") },
                        )
                    }
                }
                items(s.home?.volumes.orEmpty().filter { !it.readOnly }, key = { "v:" + it.ref.rawValue() }) { volume ->
                    AssistChip(
                        onClick = { onOpen(volume.ref, volume.label) },
                        label = { Text(volume.label) },
                        leadingIcon = { Icon(BrowserIcons.Drive, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
                items(s.pinned, key = { "p:" + it.ref }) { pin ->
                    AssistChip(
                        onClick = { onOpen(com.pocketsteward.app.storage.parseFileRef(pin.ref), pin.name) },
                        label = { Text(pin.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp)) },
                        leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
                items(s.home?.shortcuts.orEmpty(), key = { "s:" + it.first.rawValue() }) { (ref, label) ->
                    AssistChip(onClick = { onOpen(ref, label) }, label = { Text(label) })
                }
            }
            Crumbs(d.crumbs, onCrumb)
            HorizontalDivider()
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    d.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    d.error != null -> Centered(d.error)
                    d.folders.isEmpty() -> Centered("No folders in here. You can ${verb.lowercase()} to this one, or make a new folder.")
                    else -> LazyColumn(Modifier.fillMaxSize()) {
                        items(d.folders, key = { it.key }) { folder ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onOpen(folder.ref, folder.name) }
                                    .heightIn(min = 56.dp)
                                    .padding(horizontal = 24.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                FileVisual(name = folder.name, location = null, isDirectory = true, size = 36.dp)
                                Text(
                                    folder.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { naming = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(BrowserIcons.NewFolder, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text("New folder", modifier = Modifier.padding(start = 8.dp))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onBrowseInstead, modifier = Modifier.heightIn(min = 48.dp)) { Text("Browse instead") }
            }
            Button(
                onClick = onConfirm,
                enabled = !d.loading && d.error == null,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).heightIn(min = 56.dp),
            ) {
                Text("$verb to $here", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    if (naming) {
        NameDialog(
            title = "New folder in $here",
            initial = "",
            confirm = "$verb into it",
            onConfirm = { name ->
                naming = false
                onConfirmNewFolder(name)
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun NameDialog(
    title: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    suffix: String? = null,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                suffix = suffix?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) onConfirm(text) }),
            )
        },
        confirmButton = { Button(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DetailsDialog(item: BrowserItem, folderSize: FolderSize?, onDismiss: () -> Unit) {
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailLine("Type", if (item.isDirectory) "Folder" else FileKind.of(item.name, item.mimeType).spokenName)
                if (!item.isDirectory) DetailLine("Size", "${formatBytes(item.sizeBytes)} (${"%,d".format(item.sizeBytes)} bytes)")
                if (item.isDirectory) {
                    DetailLine(
                        "Size",
                        when {
                            folderSize == null -> "Adding it up…"
                            !folderSize.done -> "${formatBytes(folderSize.bytes)} so far, still adding…"
                            folderSize.capped -> "More than ${formatBytes(folderSize.bytes)} (stopped counting at ${"%,d".format(folderSize.files + folderSize.folders)} items)"
                            else -> formatBytes(folderSize.bytes)
                        },
                    )
                    if (folderSize != null && (folderSize.files > 0 || folderSize.folders > 0)) {
                        DetailLine(
                            if (folderSize.done) "Inside, all levels" else "Inside so far",
                            "${"%,d".format(folderSize.files)} ${if (folderSize.files == 1) "file" else "files"}, " +
                                "${"%,d".format(folderSize.folders)} ${if (folderSize.folders == 1) "folder" else "folders"}",
                        )
                    }
                }
                item.childCount?.let { DetailLine("Directly inside", if (it == 1) "1 item" else "$it items") }
                item.modifiedAt?.let { DetailLine("Modified", fmt.format(Date(it))) }
                DetailLine("Location", (item.ref as? FileRef.Direct)?.absolutePath ?: item.ref.rawValue())
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---- Intents ----------------------------------------------------------------

/**
 * A tap opens the file straight in the app Android has for it, with leave to
 * save changes back. [chooser] is "Open with": it always shows the list of apps.
 */
private fun openItem(context: Context, item: BrowserItem, chooser: Boolean = false) {
    openDirectFile(
        context,
        item.ref.rawValue(),
        item.name,
        BrowserLogic.extensionOf(item.name),
        chooser = chooser,
        allowEdit = true,
    )
}

/** A content URI another app can read: a FileProvider URI for plain paths, the document URI for granted folders. */
internal fun contentUriFor(context: Context, item: BrowserItem): Uri? = when (val ref = item.ref) {
    is FileRef.Direct -> runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(ref.absolutePath))
    }.getOrNull()
    is FileRef.Saf -> Uri.parse(ref.documentUri)
    is FileRef.Child -> null
}

internal fun mimeOf(item: BrowserItem): String =
    item.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(com.pocketsteward.app.browser.BrowserLogic.extensionOf(item.name))
        ?: "application/octet-stream"

private fun shareItems(context: Context, items: List<BrowserItem>) {
    val files = items.filter { !it.isDirectory }
    val uris = files.mapNotNull { contentUriFor(context, it) }
    if (uris.isEmpty()) {
        Toast.makeText(context, "Nothing shareable selected.", Toast.LENGTH_SHORT).show()
        return
    }
    val types = files.map(::mimeOf).distinct()
    val type = when {
        types.size == 1 -> types.single()
        types.map { it.substringBefore('/') }.distinct().size == 1 -> types.first().substringBefore('/') + "/*"
        else -> "*/*"
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }.apply {
        setType(type)
        clipData = ClipData.newRawUri(null, uris.first()).also { clip -> uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share")) }
        .onFailure { Toast.makeText(context, "No app can receive this.", Toast.LENGTH_SHORT).show() }
}

internal fun matchesPick(item: BrowserItem, mimeTypes: List<String>): Boolean {
    if (mimeTypes.isEmpty() || mimeTypes.any { it == "*/*" || it == "*" }) return true
    val mime = mimeOf(item)
    return mimeTypes.any { wanted ->
        if (wanted.endsWith("/*")) mime.startsWith(wanted.removeSuffix("*")) else mime.equals(wanted, ignoreCase = true)
    }
}
