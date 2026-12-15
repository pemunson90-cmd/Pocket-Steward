package com.pocketsteward.app.ui.browser

import android.os.StatFs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketsteward.app.browser.BrowserItem
import com.pocketsteward.app.browser.BrowserLogic
import com.pocketsteward.app.browser.BrowserSort
import com.pocketsteward.app.browser.ClipMode
import com.pocketsteward.app.browser.Clipboard
import com.pocketsteward.app.browser.WalkedFolder
import com.pocketsteward.app.content.ask.AskRetrieval
import com.pocketsteward.app.content.index.ContentSearchDatabase
import com.pocketsteward.app.data.db.FileRecord
import com.pocketsteward.app.data.db.TaskRunStatus
import com.pocketsteward.app.data.settings.BrowserViewSettings
import com.pocketsteward.app.data.settings.PinnedFolder
import com.pocketsteward.app.data.settings.StorageAccessState
import com.pocketsteward.app.di.AppContainer
import com.pocketsteward.app.executor.CompositeFileIndex
import com.pocketsteward.app.executor.SingleFolderIndex
import com.pocketsteward.app.plan.AgentPlan
import com.pocketsteward.app.plan.FileIndex
import com.pocketsteward.app.plan.PlanValidator
import com.pocketsteward.app.plan.ReviewedSources
import com.pocketsteward.app.plan.SourcePrecondition
import com.pocketsteward.app.plan.PlannedOperation
import com.pocketsteward.app.plan.RejectedOperation
import com.pocketsteward.app.browser.SortKey
import com.pocketsteward.app.browser.ZipWork
import com.pocketsteward.app.storage.DirectVolumes
import com.pocketsteward.app.storage.FileEntry
import com.pocketsteward.app.storage.FileRef
import com.pocketsteward.app.storage.StorageAccessMode
import com.pocketsteward.app.storage.child
import com.pocketsteward.app.storage.StorageGateway
import com.pocketsteward.app.storage.knownParentOrNull
import com.pocketsteward.app.storage.parseFileRef
import com.pocketsteward.app.storage.rawValue
import com.pocketsteward.app.ui.components.FileKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The fixed groups on the Files home screen. */
enum class BrowserCategory(val label: String, val kinds: List<FileKind>) {
    IMAGES("Images", listOf(FileKind.IMAGE)),
    VIDEOS("Videos", listOf(FileKind.VIDEO)),
    AUDIO("Audio", listOf(FileKind.AUDIO)),
    DOCUMENTS(
        "Documents",
        listOf(FileKind.PDF, FileKind.DOCUMENT, FileKind.SPREADSHEET, FileKind.SLIDES, FileKind.TEXT, FileKind.EBOOK),
    ),
    APPS("Apps", listOf(FileKind.APP)),
    ARCHIVES("Archives", listOf(FileKind.ARCHIVE)),
    RECENT("Recent", emptyList()),
}

sealed interface BrowserLocation {
    data object Home : BrowserLocation
    data class Folder(val ref: FileRef) : BrowserLocation
    data class Category(val category: BrowserCategory) : BrowserLocation
    /**
     * [within] set means "search this folder and everything under it", walked
     * live. Null searches the whole library. [limit] grows by one page each
     * time the person asks for more results.
     */
    data class Search(
        val query: String,
        val within: FileRef? = null,
        val withinName: String? = null,
        val limit: Int = SEARCH_PAGE,
    ) : BrowserLocation
}

const val SEARCH_PAGE = 300

data class Crumb(val ref: FileRef, val name: String)

data class CategoryStat(val category: BrowserCategory, val files: Int, val bytes: Long)

data class HomeData(
    val totalBytes: Long?,
    val freeBytes: Long?,
    val stats: List<CategoryStat>,
    val libraryFiles: Int,
    val libraryReady: Boolean,
    /** Standard folders that exist on this phone, as (folder, label). */
    val shortcuts: List<Pair<FileRef, String>> = emptyList(),
    /** SD cards and USB drives plugged in right now. Internal storage is not in this list. */
    val volumes: List<VolumeInfo> = emptyList(),
)

/** One extra drive on the Files home. */
data class VolumeInfo(
    val ref: FileRef,
    val label: String,
    val totalBytes: Long?,
    val freeBytes: Long?,
    val readOnly: Boolean,
)

/**
 * The "Move to" / "Copy to" folder list. It browses on its own, so the screen
 * behind it stays where it was.
 */
data class DestinationPicker(
    val mode: ClipMode,
    val items: List<BrowserItem>,
    val folder: FileRef,
    val crumbs: List<Crumb>,
    val folders: List<BrowserItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

/** Running total for the folder shown in Details. */
data class FolderSize(
    val key: String,
    val bytes: Long,
    val files: Int,
    val folders: Int,
    val done: Boolean,
    /** Stopped counting at the safety limit; the real total is larger. */
    val capped: Boolean = false,
)

/** A change waiting on the confirmation sheet. Nothing has touched storage yet. */
data class PendingPlan(
    val goal: String,
    val accepted: List<PlannedOperation>,
    val rejected: List<RejectedOperation>,
    val notes: List<String>,
    internal val index: FileIndex,
    /** Clear the clipboard once this runs (a paste). */
    internal val consumesClipboard: Boolean,
    /**
     * Source size/modified-time captured when this sheet was built. Confirm
     * re-syncs index records from the live files, so without this snapshot an
     * edit made while the sheet was open would pass as unchanged.
     */
    internal val reviewedSources: Map<String, SourcePrecondition> = emptyMap(),
    /** Private scratch folder a zip or unpack was prepared in; cleared once the plan is finished or dropped. */
    internal val staging: File? = null,
)

data class TaskOutcome(val taskRunId: Long, val message: String, val canUndo: Boolean)

/** A search hit inside a document, from the content index. */
data class ContentHit(val item: BrowserItem, val snippet: String, val page: Int?)

data class BrowserUiState(
    val ready: Boolean = false,
    val noAccess: Boolean = false,
    val location: BrowserLocation = BrowserLocation.Home,
    val crumbs: List<Crumb> = emptyList(),
    val items: List<BrowserItem> = emptyList(),
    val contentHits: List<ContentHit> = emptyList(),
    val loading: Boolean = false,
    val message: String? = null,
    val sort: BrowserSort = BrowserSort(),
    val showHidden: Boolean = false,
    val grid: Boolean = false,
    val selection: Set<String> = emptySet(),
    val clipboard: Clipboard? = null,
    val pending: PendingPlan? = null,
    val working: String? = null,
    val outcome: TaskOutcome? = null,
    val home: HomeData? = null,
    val rootRef: FileRef? = null,
    val mode: StorageAccessMode? = null,
    val pinned: List<PinnedFolder> = emptyList(),
    val destination: DestinationPicker? = null,
    val folderSize: FolderSize? = null,
    /** More search results exist past the ones shown. */
    val moreResults: Boolean = false,
) {
    val selectedItems: List<BrowserItem> get() = items.filter { it.key in selection }
    val inSelection: Boolean get() = selection.isNotEmpty()
    val currentFolder: FileRef? get() = (location as? BrowserLocation.Folder)?.ref
    fun isPinned(ref: FileRef): Boolean = pinned.any { it.ref.trimEnd('/') == ref.rawValue().trimEnd('/') }
}

/**
 * The Files tab. Folders are listed live from storage, so what you see is
 * what is on the phone right now. Categories, recents and name search read
 * the background library, which is instant but can trail by a refresh.
 *
 * Every change goes the long way on purpose: build operations, validate
 * them against live listings of the folders involved, show them on a
 * confirmation sheet, then hand the approved plan to the same executor as
 * everything else, which journals it for Undo. Trash is a move into
 * Pocket Steward's recoverable Trash. Nothing here deletes.
 */
class BrowserViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val _state = MutableStateFlow(BrowserUiState())
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()

    private val history = ArrayDeque<Pair<BrowserLocation, List<Crumb>>>()
    private var raw: List<BrowserItem> = emptyList()

    /** Parent of every item shown so far, by key; granted-folder URIs can't be walked upward. */
    private val knownParents = HashMap<String, String>()
    private var loadJob: Job? = null
    private var access: StorageAccessState = StorageAccessState()

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        access = container.settingsRepository.storageAccessState.first()
        val mode = access.mode
        if (mode == null) {
            _state.update { it.copy(ready = true, noAccess = true) }
            return
        }
        val root = withContext(Dispatchers.IO) { runCatching { container.library.root(access) }.getOrNull() }
        val view = runCatching { container.settingsRepository.browserViewSettings.first() }.getOrDefault(BrowserViewSettings())
        _state.update {
            it.copy(
                ready = true,
                rootRef = root,
                mode = mode,
                sort = BrowserSort(SortKey.entries.firstOrNull { k -> k.name == view.sortKey } ?: SortKey.NAME, view.sortDescending),
                grid = view.grid,
                showHidden = view.showHidden,
            )
        }
        viewModelScope.launch {
            container.settingsRepository.pinnedFolders.collect { pins -> _state.update { it.copy(pinned = pins) } }
        }
        withContext(Dispatchers.IO) { ZipWork.sweepStale(container.appContextForUi) }
        loadHome()
    }

    /** The view (sort, list or grid, hidden files) is remembered the moment it changes. */
    private fun persistView() {
        val s = _state.value
        viewModelScope.launch {
            runCatching {
                container.settingsRepository.setBrowserViewSettings(
                    BrowserViewSettings(s.sort.key.name, s.sort.descending, s.grid, s.showHidden),
                )
            }
        }
    }

    private val gateway: StorageGateway get() = container.gatewayFor(access.mode ?: StorageAccessMode.DIRECT)

    private val libraryKey: String? get() = _state.value.rootRef?.rawValue()

    /** Mounted drives, refreshed whenever the Files home loads. Internal storage is first. */
    @Volatile
    private var volumes: List<DirectVolumes.Volume> = emptyList()

    /**
     * The top of whichever drive [raw] is on. The app's own Trash sits under
     * each drive's top folder, so "is this the Trash" has to be asked per drive.
     */
    private fun rootKeyFor(raw: String): String? {
        if (access.mode != StorageAccessMode.DIRECT) return libraryKey
        val path = raw.trimEnd('/')
        return volumes.firstOrNull { !it.primary && (path == it.root || path.startsWith(it.root + "/")) }?.root ?: libraryKey
    }

    private fun sameDrive(a: String, b: String): Boolean = rootKeyFor(a) == rootKeyFor(b)

    // ---- Navigation --------------------------------------------------------

    fun goHome() {
        history.clear()
        navigate(BrowserLocation.Home, emptyList(), push = false)
    }

    fun openFolder(ref: FileRef, name: String) {
        val s = _state.value
        val crumbs = when {
            s.location is BrowserLocation.Folder -> s.crumbs + Crumb(ref, name)
            else -> crumbsFor(ref, name)
        }
        navigate(BrowserLocation.Folder(ref), crumbs, push = true)
    }

    fun openRoot() {
        val root = _state.value.rootRef ?: return
        navigate(BrowserLocation.Folder(root), listOf(Crumb(root, rootName())), push = true)
    }

    /** Opens the top of an SD card or USB drive. */
    fun openVolume(volume: VolumeInfo) =
        navigate(BrowserLocation.Folder(volume.ref), listOf(Crumb(volume.ref, volume.label)), push = true)

    fun openPinned(pin: PinnedFolder) {
        val ref = parseFileRef(pin.ref)
        viewModelScope.launch {
            val there = withContext(Dispatchers.IO) { runCatching { gateway.exists(ref) && gateway.stat(ref).isDirectory }.getOrDefault(false) }
            if (there) {
                navigate(BrowserLocation.Folder(ref), crumbsFor(ref, pin.name), push = true)
            } else {
                _state.update { it.copy(message = "${pin.name} isn't there right now. If it's on a drive, plug the drive in; otherwise unpin it from its menu.") }
            }
        }
    }

    fun togglePin(ref: FileRef, name: String) {
        val current = _state.value.pinned
        val key = ref.rawValue().trimEnd('/')
        val pinnedAlready = current.any { it.ref.trimEnd('/') == key }
        val updated = if (pinnedAlready) current.filter { it.ref.trimEnd('/') != key } else current + PinnedFolder(ref.rawValue(), name)
        viewModelScope.launch {
            runCatching { container.settingsRepository.setPinnedFolders(updated) }
            _state.update { it.copy(message = if (pinnedAlready) "Unpinned $name." else "Pinned $name to the Files home.") }
        }
    }

    fun unpin(pin: PinnedFolder) = togglePin(parseFileRef(pin.ref), pin.name)

    /** Opens the folder an item from a category or search sits in. */
    fun showInFolder(item: BrowserItem) {
        val parent = item.parentRef ?: item.ref.knownParentOrNull() ?: return
        navigate(BrowserLocation.Folder(parent), crumbsFor(parent, parent.displayName()), push = true)
    }

    fun openCrumb(index: Int) {
        val crumbs = _state.value.crumbs
        if (index !in crumbs.indices || index == crumbs.lastIndex) return
        navigate(BrowserLocation.Folder(crumbs[index].ref), crumbs.take(index + 1), push = true)
    }

    fun openCategory(category: BrowserCategory) = navigate(BrowserLocation.Category(category), emptyList(), push = true)

    /** [within] null searches everything; a folder searches that folder and all folders under it. */
    fun search(query: String, within: FileRef? = null, withinName: String? = null) {
        val q = query.trim()
        if (q.isEmpty()) return
        navigate(BrowserLocation.Search(q, within, withinName), emptyList(), push = _state.value.location !is BrowserLocation.Search)
    }

    /** Another page of results for the search on screen. */
    fun showMoreResults() {
        val loc = _state.value.location as? BrowserLocation.Search ?: return
        val more = loc.copy(limit = loc.limit + SEARCH_PAGE)
        _state.update { it.copy(location = more) }
        reload()
    }

    /** True when back was handled here; false means leave the tab. */
    fun back(): Boolean {
        val s = _state.value
        if (s.inSelection) {
            clearSelection()
            return true
        }
        if (s.location is BrowserLocation.Folder && s.crumbs.size > 1) {
            val parent = s.crumbs.dropLast(1)
            navigate(BrowserLocation.Folder(parent.last().ref), parent, push = false)
            return true
        }
        val previous = history.removeLastOrNull() ?: return if (s.location != BrowserLocation.Home) {
            navigate(BrowserLocation.Home, emptyList(), push = false)
            true
        } else {
            false
        }
        navigate(previous.first, previous.second, push = false)
        return true
    }

    private fun navigate(location: BrowserLocation, crumbs: List<Crumb>, push: Boolean) {
        val s = _state.value
        if (push && s.location != location) history.addLast(s.location to s.crumbs)
        if (history.size > 50) history.removeFirst()
        _state.update {
            it.copy(location = location, crumbs = crumbs, selection = emptySet(), items = emptyList(), contentHits = emptyList(), message = null, moreResults = false)
        }
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            when (val loc = _state.value.location) {
                BrowserLocation.Home -> loadHome()
                is BrowserLocation.Folder -> loadFolder(loc.ref)
                is BrowserLocation.Category -> loadCategory(loc.category)
                is BrowserLocation.Search -> loadSearch(loc)
            }
        }
    }

    private fun rootName(): String =
        if (access.mode == StorageAccessMode.SAF) "Granted folder" else "Internal storage"

    /** Breadcrumbs from the storage root, for plain paths; granted-folder URIs can only show root and target. */
    private fun crumbsFor(ref: FileRef, name: String): List<Crumb> {
        val primary = _state.value.rootRef ?: return listOf(Crumb(ref, name))
        val path = (ref as? FileRef.Direct)?.absolutePath?.trimEnd('/')
        // A folder on an SD card or USB drive starts its trail at that drive.
        val volume = if (access.mode == StorageAccessMode.DIRECT && path != null) {
            volumes.firstOrNull { !it.primary && (path == it.root || path.startsWith(it.root + "/")) }
        } else {
            null
        }
        val root: FileRef = volume?.let { FileRef.Direct(it.root) } ?: primary
        val rootLabel = volume?.label ?: rootName()
        val rootPath = (root as? FileRef.Direct)?.absolutePath?.trimEnd('/')
        if (rootPath != null && path != null && (path == rootPath || path.startsWith("$rootPath/"))) {
            val crumbs = mutableListOf(Crumb(root, rootLabel))
            var acc = rootPath
            path.removePrefix(rootPath).split('/').filter { it.isNotEmpty() }.forEach { seg ->
                acc = "$acc/$seg"
                crumbs += Crumb(FileRef.Direct(acc), seg)
            }
            return crumbs
        }
        return if (ref.rawValue().trimEnd('/') == root.rawValue().trimEnd('/')) {
            listOf(Crumb(root, rootName()))
        } else {
            listOf(Crumb(root, rootName()), Crumb(ref, name))
        }
    }

    // ---- Loading -----------------------------------------------------------

    private suspend fun loadHome() {
        val root = _state.value.rootRef ?: return
        _state.update { it.copy(loading = true) }
        val home = withContext(Dispatchers.IO) {
            val key = root.rawValue()
            val dao = container.database.fileRecordDao()
            val byExt = runCatching { dao.libraryExtensionStats(key) }.getOrDefault(emptyList())
            val stats = BrowserCategory.entries.filter { it != BrowserCategory.RECENT }.map { cat ->
                val exts = FileKind.extensionsOf(*cat.kinds.toTypedArray()).toSet()
                val rows = byExt.filter { it.extension in exts }
                CategoryStat(cat, rows.sumOf { it.fileCount }, rows.sumOf { it.totalBytes })
            }
            val space = (root as? FileRef.Direct)?.let {
                runCatching { StatFs(it.absolutePath).let { fs -> fs.totalBytes to fs.availableBytes } }.getOrNull()
            }
            val status = runCatching { container.library.status(access) }.getOrNull()
            val shortcuts = (root as? FileRef.Direct)?.absolutePath?.let { base ->
                listOf("Download" to "Downloads", "DCIM" to "Camera", "Pictures" to "Pictures", "Documents" to "Documents", "Movies" to "Movies", "Music" to "Music")
                    .filter { (dir, _) -> File("$base/$dir").isDirectory }
                    .map { (dir, label) -> FileRef.Direct("$base/$dir") to label }
            }.orEmpty()
            val drives = if (access.mode == StorageAccessMode.DIRECT) {
                volumes = DirectVolumes.mounted(container.appContextForUi)
                volumes.filter { !it.primary }.map { v ->
                    val fs = runCatching { StatFs(v.root).let { fs -> fs.totalBytes to fs.availableBytes } }.getOrNull()
                    VolumeInfo(FileRef.Direct(v.root), v.label, fs?.first, fs?.second, v.readOnly)
                }
            } else {
                emptyList()
            }
            HomeData(
                volumes = drives,
                shortcuts = shortcuts,
                totalBytes = space?.first,
                freeBytes = space?.second,
                stats = stats,
                libraryFiles = status?.fileCount ?: 0,
                libraryReady = status?.lastCompletedAt != null,
            )
        }
        _state.update { it.copy(home = home, loading = false) }
    }

    private suspend fun loadFolder(dir: FileRef) {
        _state.update { it.copy(loading = true, message = null) }
        try {
            val items = withContext(Dispatchers.IO) { listFolder(dir) }
            raw = items
            publishItems()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            raw = emptyList()
            _state.update { it.copy(items = emptyList(), loading = false, message = "Couldn't open this folder: ${t.message ?: t.javaClass.simpleName}") }
        }
    }

    private suspend fun listFolder(dir: FileRef): List<BrowserItem> {
        val g = gateway
        return g.listChildren(dir).map { entry ->
            val meta = runCatching { g.stat(entry.ref) }.getOrNull()
            val count = if (entry.isDirectory && entry.ref is FileRef.Direct) {
                runCatching { File(entry.ref.absolutePath).list()?.size }.getOrNull()
            } else {
                null
            }
            BrowserItem(
                ref = entry.ref,
                name = entry.displayName,
                isDirectory = entry.isDirectory,
                sizeBytes = meta?.sizeBytes ?: 0L,
                modifiedAt = meta?.modifiedAtEpochMs,
                mimeType = meta?.mimeType,
                isHidden = meta?.isHidden ?: entry.displayName.startsWith("."),
                parentRef = dir,
                childCount = count,
            )
        }
    }

    private suspend fun loadCategory(category: BrowserCategory) {
        val key = libraryKey ?: return
        _state.update { it.copy(loading = true) }
        val records = withContext(Dispatchers.IO) {
            val dao = container.database.fileRecordDao()
            if (category == BrowserCategory.RECENT) {
                dao.libraryRecentFiles(key, 300)
            } else {
                dao.libraryFilesByExtension(key, FileKind.extensionsOf(*category.kinds.toTypedArray()), 2_000)
            }
        }
        raw = records.map { it.toItem() }
        publishItems(keepLibraryOrder = category == BrowserCategory.RECENT)
        if (records.isEmpty()) {
            _state.update { it.copy(message = libraryEmptyMessage()) }
        }
    }

    private suspend fun loadSearch(loc: BrowserLocation.Search) {
        val query = loc.query
        _state.update { it.copy(loading = true) }
        val withinPath = loc.within?.rawValue()?.trimEnd('/')
        var capped = false
        val found: List<BrowserItem> = if (loc.within != null) {
            // "Search here" walks the folder as it is right now, so it also
            // finds files the background library hasn't caught up with.
            val walk = withContext(Dispatchers.IO) { searchFolder(loc.within, query, loc.limit + 1) }
            capped = walk.second
            walk.first
        } else {
            val key = libraryKey ?: return
            withContext(Dispatchers.IO) {
                val escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
                container.database.fileRecordDao().librarySearchByName(key, "%$escaped%", loc.limit + 1)
            }.map { it.toItem() }
        }
        val more = found.size > loc.limit
        raw = found.take(loc.limit)
        publishItems(keepLibraryOrder = true)
        // Inside documents, from the content index, when it has anything.
        val hits = withContext(Dispatchers.IO) {
            runCatching {
                val keywords = AskRetrieval.keywords(query).ifEmpty { listOf(query.lowercase()) }
                val match = AskRetrieval.ftsQuery(keywords) ?: return@runCatching emptyList()
                val dao = ContentSearchDatabase.getInstance(container.appContextForUi).contentIndexDao()
                val rows = container.verifyAskCandidates(dao.askCandidateRows(match, 300))
                AskRetrieval.rank(rows, keywords, maxPassages = 30, perFile = 1, excerptChars = 180)
                    .filter { p -> withinPath == null || p.stableRef.startsWith("$withinPath/") }
                    .map { p ->
                        val ref = parseFileRef(p.stableRef)
                        ContentHit(
                            item = BrowserItem(ref, p.displayName, false, 0, null, null, false, p.parentRef?.let(::parseFileRef)),
                            snippet = p.excerpt,
                            page = p.pageNumber,
                        )
                    }
            }.getOrDefault(emptyList())
        }
        val where = loc.withinName?.let { " in $it" }.orEmpty()
        _state.update {
            it.copy(
                contentHits = hits,
                moreResults = more,
                message = when {
                    found.isEmpty() && hits.isEmpty() && loc.within != null -> "Nothing named or containing “$query”$where."
                    found.isEmpty() && hits.isEmpty() -> "Nothing named or containing “$query”. ${libraryEmptyMessage()}"
                    capped -> "This folder is very large, so the search stopped early. Search a folder further in for the rest."
                    else -> null
                },
            )
        }
    }

    /**
     * Names under [folder] containing [query], walked breadth first so the
     * nearest matches come first. Stops at [max] matches or after
     * [MAX_SEARCH_VISITS] entries; the second value says the visit limit was hit.
     */
    private suspend fun searchFolder(folder: FileRef, query: String, max: Int): Pair<List<BrowserItem>, Boolean> {
        val needle = query.lowercase()
        val g = gateway
        val out = mutableListOf<BrowserItem>()
        val queue = ArrayDeque<FileRef>()
        queue.addLast(folder)
        var visited = 0
        var capped = false
        val trashKey = rootKeyFor(folder.rawValue())
        val showHidden = _state.value.showHidden
        while (queue.isNotEmpty() && out.size < max) {
            currentCoroutineContext().ensureActive()
            val dir = queue.removeFirst()
            val children = runCatching { g.listChildren(dir) }.getOrNull() ?: continue
            for (c in children) {
                if (++visited > MAX_SEARCH_VISITS) {
                    capped = true
                    break
                }
                // Hidden things stay out unless "Show hidden" is on, same as the folder list.
                if (!showHidden && c.displayName.startsWith(".")) continue
                if (c.displayName.lowercase().contains(needle)) {
                    val meta = runCatching { g.stat(c.ref) }.getOrNull()
                    out += BrowserItem(
                        ref = c.ref,
                        name = c.displayName,
                        isDirectory = c.isDirectory,
                        sizeBytes = meta?.sizeBytes ?: 0L,
                        modifiedAt = meta?.modifiedAtEpochMs,
                        mimeType = meta?.mimeType,
                        isHidden = meta?.isHidden ?: c.displayName.startsWith("."),
                        parentRef = dir,
                    )
                    if (out.size >= max) break
                }
                // The app's own Trash is not somewhere to go looking.
                if (c.isDirectory && !BrowserLogic.isInsideTrash(c.ref.rawValue(), trashKey)) queue.addLast(c.ref)
            }
            if (capped) break
        }
        return out to capped
    }

    private suspend fun libraryEmptyMessage(): String {
        val ready = withContext(Dispatchers.IO) { runCatching { container.library.status(access).lastCompletedAt != null }.getOrDefault(false) }
        return if (ready) "" else "The file library is still being built; results fill in as it finishes."
    }

    private fun FileRecord.toItem() = BrowserItem(
        ref = parseFileRef(stableRef),
        name = displayName,
        isDirectory = isDirectory,
        sizeBytes = sizeBytes,
        modifiedAt = modifiedAt,
        mimeType = mimeType,
        isHidden = isHidden,
        parentRef = parentRef?.let(::parseFileRef),
    )

    private fun publishItems(keepLibraryOrder: Boolean = false) {
        raw.forEach { item -> item.parentRef?.let { knownParents[item.key] = it.rawValue() } }
        val s = _state.value
        val shown = if (keepLibraryOrder && s.sort == BrowserSort()) {
            raw.filter { s.showHidden || (!it.isHidden && !it.name.startsWith(".")) }
        } else {
            BrowserLogic.sort(raw, s.sort, s.showHidden)
        }
        _state.update { it.copy(items = shown, loading = false, selection = it.selection.intersect(shown.map { i -> i.key }.toSet())) }
    }

    fun setSort(sort: BrowserSort) {
        _state.update { it.copy(sort = sort) }
        publishItems()
        persistView()
    }

    fun toggleHidden() {
        _state.update { it.copy(showHidden = !it.showHidden) }
        publishItems()
        persistView()
    }

    fun toggleGrid() {
        _state.update { it.copy(grid = !it.grid) }
        persistView()
    }

    // ---- Selection and clipboard ------------------------------------------

    fun toggleSelected(item: BrowserItem) = _state.update {
        it.copy(selection = if (item.key in it.selection) it.selection - item.key else it.selection + item.key)
    }

    fun selectAll() = _state.update { it.copy(selection = it.items.map { i -> i.key }.toSet()) }

    fun clearSelection() = _state.update { it.copy(selection = emptySet()) }

    fun cut() = clip(ClipMode.MOVE)

    fun copy() = clip(ClipMode.COPY)

    private fun clip(mode: ClipMode) {
        val items = allowed(_state.value.selectedItems, moving = mode == ClipMode.MOVE) ?: return
        if (items.isEmpty()) return
        _state.update { it.copy(clipboard = Clipboard(mode, items), selection = emptySet()) }
    }

    fun clearClipboard() = _state.update { it.copy(clipboard = null) }

    // ---- Proposing changes -------------------------------------------------

    fun paste() {
        val s = _state.value
        val clip = s.clipboard ?: return
        val dest = s.currentFolder ?: return
        transfer(clip, dest, newFolder = null, consumesClipboard = true)
    }

    /**
     * Moves or copies [clip] into [dest], or into a folder named [newFolder]
     * created inside it as the first step of the same plan.
     */
    private fun transfer(clip: Clipboard, dest: FileRef, newFolder: String?, consumesClipboard: Boolean) {
        if (BrowserLogic.isInsideTrash(dest.rawValue(), rootKeyFor(dest.rawValue()))) {
            _state.update { it.copy(message = "That's Pocket Steward's Trash. Use Trash on the files instead, so they can be restored.") }
            return
        }
        if (newFolder != null) {
            BrowserLogic.validName(newFolder)?.let { problem ->
                _state.update { it.copy(message = problem) }
                return
            }
        }
        propose(consumesClipboard = consumesClipboard) {
            val parentListing = gateway.listChildren(dest)
            val folderName = newFolder?.trim()?.let { wanted ->
                // An existing folder of that name is simply used; a file of that name is stepped around.
                val same = parentListing.firstOrNull { it.displayName.equals(wanted, ignoreCase = true) }
                when {
                    same == null -> wanted
                    same.isDirectory -> null
                    else -> BrowserLogic.uniqueName(wanted, parentListing.map { it.displayName }.toSet())
                }
            }
            val existingFolder = newFolder?.trim()?.let { wanted ->
                parentListing.firstOrNull { it.isDirectory && it.displayName.equals(wanted, ignoreCase = true) }
            }
            val target = when {
                folderName != null -> dest.child(folderName)
                existingFolder != null -> existingFolder.ref
                else -> dest
            }
            val targetListing: List<FileEntry> = when {
                folderName != null -> emptyList()
                existingFolder != null -> gateway.listChildren(existingFolder.ref)
                else -> parentListing
            }
            val skipped = mutableListOf<String>()
            // A folder can only change drives as a copy: moving it would need the
            // old one removed file by file, and this app never deletes.
            val items = clip.items.filter { item ->
                val crossDrive = clip.mode == ClipMode.MOVE && item.isDirectory && !sameDrive(item.key, target.rawValue())
                if (crossDrive) skipped += "${item.name} is a folder on another drive. Use Copy to for it; folders move only within one drive."
                !crossDrive
            }
            val effective = clip.copy(items = items)
            val walked = mutableMapOf<String, WalkedFolder>()
            val walkedDirs = mutableListOf<Pair<FileRef, List<FileEntry>>>()
            if (clip.mode == ClipMode.COPY) {
                items.filter { it.isDirectory }.forEach { folder ->
                    walk(folder.ref, folder.name, walkedDirs, budget = intArrayOf(MAX_COPY_FILES))?.let { walked[folder.key] = it }
                }
            }
            val result = BrowserLogic.paste(effective, target, targetListing.map { it.displayName }.toSet(), walked)
            val operations = if (folderName != null && result.operations.isNotEmpty()) {
                listOf<PlannedOperation>(BrowserLogic.newFolder(dest, folderName)) + result.operations
            } else {
                result.operations
            }
            val sourceDirs = items.mapNotNull { it.parentRef }.distinctBy { it.rawValue() }
            val known = mutableListOf<Pair<FileRef, List<FileEntry>>>(dest to parentListing)
            if (existingFolder != null) known += existingFolder.ref to targetListing
            val listings = known +
                sourceDirs.filter { src -> known.none { it.first.rawValue().trimEnd('/') == src.rawValue().trimEnd('/') } }.map { it to gateway.listChildren(it) } +
                walkedDirs
            val verb = if (clip.mode == ClipMode.MOVE) "Move" else "Copy"
            Proposal(
                goal = "$verb ${plural(items.size, "item")} to ${target.displayName()}",
                operations = operations,
                index = indexOf(listings),
                notes = skipped + result.skipped + if (walked.values.any { it.fileCount >= MAX_COPY_FILES }) {
                    listOf("Folder copies stop at ${"%,d".format(MAX_COPY_FILES)} files; the rest weren't included.")
                } else {
                    emptyList()
                },
            )
        }
    }

    // ---- Move to / Copy to -------------------------------------------------

    /** Opens the folder list for [items], starting where the person already is. */
    fun chooseDestination(mode: ClipMode, items: List<BrowserItem>) {
        val usable = allowed(items, moving = mode == ClipMode.MOVE) ?: return
        if (usable.isEmpty()) return
        val s = _state.value
        val start = s.currentFolder ?: usable.first().parentRef ?: s.rootRef ?: return
        val crumbs = if (s.currentFolder != null && s.crumbs.isNotEmpty()) s.crumbs else crumbsFor(start, start.displayName())
        _state.update { it.copy(destination = DestinationPicker(mode, usable, start, crumbs, loading = true)) }
        loadDestination()
    }

    fun destinationOpen(ref: FileRef, name: String) {
        val d = _state.value.destination ?: return
        _state.update { it.copy(destination = d.copy(folder = ref, crumbs = crumbsFor(ref, name), folders = emptyList(), loading = true, error = null)) }
        loadDestination()
    }

    fun destinationCrumb(index: Int) {
        val d = _state.value.destination ?: return
        val crumb = d.crumbs.getOrNull(index) ?: return
        _state.update { it.copy(destination = d.copy(folder = crumb.ref, crumbs = d.crumbs.take(index + 1), folders = emptyList(), loading = true, error = null)) }
        loadDestination()
    }

    /** One level up in the folder list; false when already at the top. */
    fun destinationUp(): Boolean {
        val d = _state.value.destination ?: return false
        if (d.crumbs.size <= 1) return false
        destinationCrumb(d.crumbs.size - 2)
        return true
    }

    private var destinationJob: Job? = null

    private fun loadDestination() {
        destinationJob?.cancel()
        destinationJob = viewModelScope.launch {
            val d = _state.value.destination ?: return@launch
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val showHidden = _state.value.showHidden
                    val trashKey = rootKeyFor(d.folder.rawValue())
                    val moving = d.items.filter { it.isDirectory }.map { it.key.trimEnd('/') }.toSet()
                    gateway.listChildren(d.folder)
                        .filter { it.isDirectory }
                        .filter { showHidden || !it.displayName.startsWith(".") }
                        .filter { !BrowserLogic.isInsideTrash(it.ref.rawValue(), trashKey) }
                        // A folder can't be put inside itself, so it isn't offered.
                        .filter { it.ref.rawValue().trimEnd('/') !in moving }
                        .map { BrowserItem(it.ref, it.displayName, true, 0L, null, null, it.displayName.startsWith("."), d.folder) }
                        .let { BrowserLogic.sort(it, BrowserSort(), showHidden = true) }
                }
            }
            _state.update { st ->
                val now = st.destination ?: return@update st
                if (now.folder.rawValue() != d.folder.rawValue()) return@update st
                st.copy(
                    destination = now.copy(
                        folders = result.getOrDefault(emptyList()),
                        loading = false,
                        error = result.exceptionOrNull()?.let { "Couldn't open this folder." },
                    ),
                )
            }
        }
    }

    /** Sends the picked items to the folder on show, or to a new folder made inside it. */
    fun destinationConfirm(newFolder: String? = null) {
        val d = _state.value.destination ?: return
        _state.update { it.copy(destination = null, selection = emptySet()) }
        transfer(Clipboard(d.mode, d.items), d.folder, newFolder, consumesClipboard = false)
    }

    /** The older way: hold the items, walk to a folder in the main list, then paste. */
    fun destinationBrowseInstead() {
        val d = _state.value.destination ?: return
        _state.update { it.copy(destination = null, clipboard = Clipboard(d.mode, d.items), selection = emptySet()) }
    }

    fun dismissDestination() {
        destinationJob?.cancel()
        _state.update { it.copy(destination = null) }
    }

    // ---- Folder size -------------------------------------------------------

    private var sizeJob: Job? = null

    /** Adds up everything inside [item] for the Details sheet, reporting as it goes. */
    fun measureFolder(item: BrowserItem) {
        sizeJob?.cancel()
        if (!item.isDirectory) return
        val key = item.key
        _state.update { it.copy(folderSize = FolderSize(key, 0, 0, 0, done = false)) }
        sizeJob = viewModelScope.launch {
            withContext(Dispatchers.IO) {
                var bytes = 0L
                var files = 0
                var folders = 0
                var capped = false
                val g = gateway
                val stack = ArrayDeque<FileRef>()
                stack.addLast(item.ref)
                var sincePublish = 0
                while (stack.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    val dir = stack.removeLast()
                    val direct = (dir as? FileRef.Direct)?.let { File(it.absolutePath).listFiles() }
                    if (direct != null) {
                        for (f in direct) {
                            if (f.isDirectory) {
                                folders++
                                stack.addLast(FileRef.Direct(f.absolutePath))
                            } else {
                                files++
                                bytes += f.length()
                            }
                        }
                        sincePublish += direct.size
                    } else if (dir !is FileRef.Direct) {
                        val children = runCatching { g.listChildren(dir) }.getOrNull().orEmpty()
                        for (c in children) {
                            if (c.isDirectory) {
                                folders++
                                stack.addLast(c.ref)
                            } else {
                                files++
                                bytes += runCatching { g.stat(c.ref).sizeBytes }.getOrDefault(0L)
                            }
                        }
                        sincePublish += children.size
                    }
                    if (files + folders > MAX_SIZE_ENTRIES) {
                        capped = true
                        break
                    }
                    if (sincePublish >= 2_000) {
                        sincePublish = 0
                        val snapshot = FolderSize(key, bytes, files, folders, done = false)
                        _state.update { if (it.folderSize?.key == key) it.copy(folderSize = snapshot) else it }
                    }
                }
                val result = FolderSize(key, bytes, files, folders, done = true, capped = capped)
                _state.update { if (it.folderSize?.key == key) it.copy(folderSize = result) else it }
            }
        }
    }

    fun clearFolderSize() {
        sizeJob?.cancel()
        _state.update { it.copy(folderSize = null) }
    }

    // ---- Zip and unzip -----------------------------------------------------

    /**
     * Packs [items] into "[name].zip" beside them. The zip is built in the
     * app's private scratch space, then arrives through the same confirm
     * sheet, journal and Undo as any copy. The originals are not touched.
     */
    fun zip(items: List<BrowserItem>, name: String) {
        if (items.isEmpty()) return
        if (!zipAvailable()) return
        BrowserLogic.validName(name)?.let { problem ->
            _state.update { it.copy(message = problem) }
            return
        }
        val dest = _state.value.currentFolder ?: items.first().parentRef ?: return
        if (BrowserLogic.isInsideTrash(dest.rawValue(), rootKeyFor(dest.rawValue()))) {
            _state.update { it.copy(message = "That's Pocket Steward's Trash; a zip can't be made in there.") }
            return
        }
        propose(consumesClipboard = false, label = "Zipping…") {
            val destListing = gateway.listChildren(dest)
            val wanted = name.trim().let { if (it.lowercase().endsWith(".zip")) it else "$it.zip" }
            val finalName = BrowserLogic.uniqueName(wanted, destListing.map { it.displayName }.toSet())
            val staging = ZipWork.newStagingDir(container.appContextForUi)
            try {
                val sources = items.mapNotNull { (it.ref as? FileRef.Direct)?.let { d -> File(d.absolutePath) } }
                val built = ZipWork.zip(sources, File(staging, finalName)) { done ->
                    _state.update { it.copy(working = "Zipping… ${plural(done, "file")}") }
                }
                val stagedRef = FileRef.Direct(staging.absolutePath)
                Proposal(
                    goal = "Create $finalName in ${dest.displayName()}",
                    operations = listOf(
                        PlannedOperation.Copy(
                            FileRef.Direct(built.file.absolutePath),
                            dest.child(finalName),
                            "New zip of ${plural(built.files, "file")} made in the Files tab.",
                        ),
                    ),
                    index = indexOf(listOf(dest to destListing, stagedRef to gateway.listChildren(stagedRef))),
                    notes = listOf(
                        "Holds ${plural(built.files, "file")}, ${com.pocketsteward.app.ui.scan.formatBytes(built.file.length())} zipped. The originals stay where they are.",
                    ) + built.skipped,
                    staging = staging,
                )
            } catch (t: Throwable) {
                ZipWork.clear(staging)
                throw t
            }
        }
    }

    /** Unpacks a zip into a new folder beside it, through the usual confirm sheet. */
    fun unzip(item: BrowserItem) {
        if (!zipAvailable()) return
        val source = (item.ref as? FileRef.Direct)?.let { File(it.absolutePath) } ?: return
        val dest = item.parentRef ?: item.ref.knownParentOrNull() ?: return
        if (BrowserLogic.isInsideTrash(dest.rawValue(), rootKeyFor(dest.rawValue()))) {
            _state.update { it.copy(message = "Restore this zip from Trash first, then unpack it.") }
            return
        }
        propose(consumesClipboard = false, label = "Unpacking…") {
            val destListing = gateway.listChildren(dest)
            val base = item.name.substringBeforeLast('.').ifBlank { "Unpacked" }
            val folderName = BrowserLogic.uniqueName(base, destListing.map { it.displayName }.toSet())
            val staging = ZipWork.newStagingDir(container.appContextForUi)
            try {
                val unpacked = ZipWork.unzip(source, File(staging, folderName), MAX_COPY_FILES) { done ->
                    _state.update { it.copy(working = "Unpacking… ${plural(done, "file")}") }
                }
                val walkedDirs = mutableListOf<Pair<FileRef, List<FileEntry>>>()
                val walked = walk(FileRef.Direct(unpacked.folder.absolutePath), folderName, walkedDirs, budget = intArrayOf(MAX_COPY_FILES + 1))
                    ?: error("The unpacked files couldn't be read back.")
                Proposal(
                    goal = "Unpack ${item.name} into ${dest.displayName()}",
                    operations = BrowserLogic.unpack(walked, dest, folderName, item.name),
                    index = indexOf(listOf(dest to destListing) + walkedDirs),
                    notes = listOf(
                        "Makes the folder $folderName with ${plural(unpacked.files, "file")}, ${com.pocketsteward.app.ui.scan.formatBytes(unpacked.bytes)}. The zip itself stays.",
                    ) + unpacked.skipped,
                    staging = staging,
                )
            } catch (t: Throwable) {
                ZipWork.clear(staging)
                throw t
            }
        }
    }

    private fun zipAvailable(): Boolean {
        if (access.mode == StorageAccessMode.DIRECT) return true
        _state.update { it.copy(message = "Zip and unzip need All files access. In granted-folder mode they aren't available.") }
        return false
    }

    fun rename(item: BrowserItem, newName: String) {
        if (allowed(listOf(item), moving = true) == null) return
        BrowserLogic.validName(newName)?.let { problem ->
            _state.update { it.copy(message = problem) }
            return
        }
        if (newName.trim() == item.name) return
        val parent = item.parentRef ?: return
        propose(consumesClipboard = false) {
            Proposal("Rename ${item.name}", listOf(BrowserLogic.rename(item, newName)), indexOf(listOf(parent to gateway.listChildren(parent))))
        }
    }

    fun newFolder(name: String) {
        BrowserLogic.validName(name)?.let { problem ->
            _state.update { it.copy(message = problem) }
            return
        }
        val dir = _state.value.currentFolder ?: return
        propose(consumesClipboard = false) {
            Proposal("New folder ${name.trim()}", listOf(BrowserLogic.newFolder(dir, name)), indexOf(listOf(dir to gateway.listChildren(dir))))
        }
    }

    fun trashSelected() = trash(_state.value.selectedItems)

    /** Proposes moving [chosen] to Trash; nothing moves until the sheet is confirmed. */
    fun trash(chosen: List<BrowserItem>) {
        val items = allowed(chosen, moving = true) ?: return
        if (items.isEmpty()) return
        propose(consumesClipboard = false) {
            val parents = items.mapNotNull { it.parentRef }.distinctBy { it.rawValue() }
            Proposal(
                goal = "Move ${plural(items.size, "item")} to Trash",
                operations = BrowserLogic.trash(items),
                index = indexOf(parents.map { it to gateway.listChildren(it) }),
                notes = listOf("Trash is recoverable: files go to Pocket Steward's Trash and can be restored or undone."),
            )
        }
    }

    fun protectCurrentFolder() {
        val dir = _state.value.currentFolder ?: return
        propose(consumesClipboard = false) {
            Proposal(
                goal = "Protect ${dir.displayName()} from sorting",
                operations = listOf(BrowserLogic.protect(dir)),
                index = indexOf(listOf(dir to gateway.listChildren(dir))),
                notes = listOf("Adds a small marker file. Automatic cleanups then leave this folder and everything in it alone."),
            )
        }
    }

    private data class Proposal(
        val goal: String,
        val operations: List<PlannedOperation>,
        val index: FileIndex,
        val notes: List<String> = emptyList(),
        val staging: File? = null,
    )

    private fun propose(consumesClipboard: Boolean, label: String = "Checking…", build: suspend () -> Proposal) {
        viewModelScope.launch {
            _state.update { it.copy(working = label) }
            try {
                val p = withContext(Dispatchers.IO) { build() }
                if (p.operations.isEmpty()) p.staging?.let { dir -> withContext(Dispatchers.IO) { ZipWork.clear(dir) } }
                val validated = PlanValidator.validate(p.operations, p.index)
                val reviewedSources = withContext(Dispatchers.IO) {
                    ReviewedSources.capture(validated.accepted, gateway)
                }
                _state.update {
                    it.copy(
                        working = null,
                        pending = if (p.operations.isEmpty() && p.notes.isNotEmpty()) null else PendingPlan(
                            goal = p.goal,
                            accepted = validated.accepted,
                            rejected = validated.rejected,
                            notes = p.notes,
                            index = p.index,
                            consumesClipboard = consumesClipboard,
                            reviewedSources = reviewedSources,
                            staging = p.staging,
                        ),
                        message = if (p.operations.isEmpty()) p.notes.joinToString(" ").ifBlank { null } else it.message,
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                _state.update { it.copy(working = null, message = t.message ?: t.javaClass.simpleName) }
            }
        }
    }

    fun dismissPending() {
        val staging = _state.value.pending?.staging
        _state.update { it.copy(pending = null) }
        // A zip or unpack that was turned down leaves nothing behind in scratch space.
        if (staging != null) viewModelScope.launch(Dispatchers.IO) { ZipWork.clear(staging) }
    }

    /** The approved plan goes to the executor and journal, exactly like a plan from the review screen. */
    fun confirmPending() {
        val pending = _state.value.pending ?: return
        if (pending.accepted.isEmpty()) {
            dismissPending()
            return
        }
        val mode = access.mode ?: return
        viewModelScope.launch {
            _state.update { it.copy(pending = null, working = "Working…", selection = emptySet()) }
            try {
                val scopeRoot = libraryKey ?: pending.accepted.firstNotNullOfOrNull { anchorOf(it)?.rawValue() } ?: ""
                val taskRunId = withContext(Dispatchers.IO) {
                    syncSourceRecords(pending.accepted)
                    container.planExecutor(mode).enqueueApproved(
                        plan = AgentPlan(pending.goal, pending.accepted, pending.reviewedSources),
                        scopeRootRef = scopeRoot,
                        storageAccessMode = mode,
                        index = pending.index,
                    )
                }
                if (pending.consumesClipboard) _state.update { it.copy(clipboard = null) }
                container.startForegroundTask(taskRunId)
                val done = withContext(Dispatchers.IO) {
                    container.database.taskRunDao().observeOverviews().first { runs ->
                        runs.firstOrNull { it.id == taskRunId }?.status?.let { it != TaskRunStatus.RUNNING } == true
                    }.first { it.id == taskRunId }
                }
                // Scratch copies are dropped once the plan has run. A paused or
                // needs-review plan keeps them, because it can still be resumed.
                if (pending.staging != null && done.status in setOf(TaskRunStatus.COMPLETED, TaskRunStatus.PARTIAL, TaskRunStatus.FAILED)) {
                    withContext(Dispatchers.IO) { ZipWork.clear(pending.staging) }
                }
                _state.update {
                    it.copy(
                        working = null,
                        outcome = TaskOutcome(
                            taskRunId = taskRunId,
                            message = outcomeMessage(pending.goal, done.status, done.summary),
                            canUndo = done.status == TaskRunStatus.COMPLETED || done.status == TaskRunStatus.PARTIAL,
                        ),
                    )
                }
                reload()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                _state.update { it.copy(working = null, message = t.message ?: t.javaClass.simpleName) }
                reload()
            }
        }
    }

    fun undo(outcome: TaskOutcome) {
        viewModelScope.launch {
            _state.update { it.copy(outcome = null, working = "Undoing…") }
            try {
                val summary = withContext(Dispatchers.IO) { container.undoExecutor.undo(outcome.taskRunId) { _, _ -> } }
                _state.update {
                    it.copy(
                        working = null,
                        message = if (summary.complete) "Undone." else "Partly undone: ${summary.messages.firstOrNull() ?: "some items had changed since"}.",
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (t: Throwable) {
                _state.update { it.copy(working = null, message = "Couldn't undo: ${t.message ?: t.javaClass.simpleName}") }
            }
            reload()
        }
    }

    fun dismissOutcome() = _state.update { it.copy(outcome = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    // ---- Helpers -----------------------------------------------------------

    /**
     * Returns the items that may be changed, or null (with a message) when
     * the whole request has to stop. Folders can't be moved, renamed or
     * trashed in granted-folder mode: the executor fingerprints what it moves
     * there and can only do that for files.
     */
    private fun allowed(items: List<BrowserItem>, moving: Boolean): List<BrowserItem>? {
        if (items.any { BrowserLogic.isAppManaged(it, rootKeyFor(it.key)) }) {
            _state.update {
                it.copy(message = "PocketSteward/Trash is managed by the app. Restore trashed files from Settings, Trash.")
            }
            return null
        }
        if (moving && access.mode == StorageAccessMode.SAF && items.any { it.isDirectory }) {
            _state.update {
                it.copy(message = "In granted-folder mode, folders can be copied but not moved, renamed or trashed. Select files instead.")
            }
            return null
        }
        return items
    }

    /**
     * The Files tab shows live listings, so the person approved what is on
     * disk now. The executor compares each source with its database record
     * and refuses the whole plan when the record is older, which the library
     * (refreshed every few hours) often is. Bringing just these records up to
     * date first makes that check compare against what was actually shown.
     * Granted-folder sources the library hasn't seen yet are added, because
     * the executor needs a record to journal them.
     */
    private suspend fun syncSourceRecords(operations: List<PlannedOperation>) {
        val dao = container.database.fileRecordDao()
        val g = gateway
        val now = System.currentTimeMillis()
        for (op in operations) {
            val source = when (op) {
                is PlannedOperation.Move -> op.source
                is PlannedOperation.Copy -> op.source
                is PlannedOperation.Rename -> op.source
                is PlannedOperation.Trash -> op.source
                else -> null
            } ?: continue
            if (source is FileRef.Child) continue
            val meta = runCatching { g.stat(source) }.getOrNull() ?: continue
            val raw = source.rawValue()
            val existing = dao.getByStableRef(raw)
            val fresh = FileRecord(
                stableRef = raw,
                displayName = meta.displayName,
                extension = meta.extension,
                mimeType = meta.mimeType,
                absolutePathOrUri = raw,
                parentRef = existing?.parentRef ?: knownParents[raw] ?: source.knownParentOrNull()?.rawValue(),
                sizeBytes = meta.sizeBytes,
                createdAt = meta.createdAtEpochMs,
                modifiedAt = meta.modifiedAtEpochMs,
                lastScannedAt = now,
                isDirectory = meta.isDirectory,
                isHidden = meta.isHidden,
            )
            if (existing != null) {
                dao.update(com.pocketsteward.app.data.db.mergeScanRecord(existing, fresh))
            } else if (source is FileRef.Saf) {
                dao.upsertFromScan(fresh)
                libraryKey?.let { dao.insertScopeTag(com.pocketsteward.app.data.db.FileScope(raw, it)) }
            }
        }
    }

    /** Walks [folder] for a copy, recording every listing so the validator can see the sources. */
    private suspend fun walk(
        folder: FileRef,
        name: String,
        listings: MutableList<Pair<FileRef, List<com.pocketsteward.app.storage.FileEntry>>>,
        budget: IntArray,
    ): WalkedFolder? {
        val children = runCatching { gateway.listChildren(folder) }.getOrNull() ?: return null
        listings += folder to children
        val files = mutableListOf<Pair<FileRef, String>>()
        val subs = mutableListOf<WalkedFolder>()
        for (c in children) {
            if (budget[0] <= 0) break
            if (c.isDirectory) {
                walk(c.ref, c.displayName, listings, budget)?.let { subs += it }
            } else {
                files += c.ref to c.displayName
                budget[0]--
            }
        }
        return WalkedFolder(folder, name, files, subs)
    }

    private fun indexOf(listings: List<Pair<FileRef, List<com.pocketsteward.app.storage.FileEntry>>>): FileIndex {
        val parts = listings.distinctBy { it.first.rawValue().trimEnd('/') }.map { (dir, children) -> SingleFolderIndex(dir, children) }
        return if (parts.size == 1) parts.single() else CompositeFileIndex(parts)
    }

    private fun anchorOf(op: PlannedOperation): FileRef? = when (op) {
        is PlannedOperation.Move -> op.source
        is PlannedOperation.Copy -> op.source
        is PlannedOperation.Rename -> op.source
        is PlannedOperation.Trash -> op.source
        is PlannedOperation.CreateDirectory -> op.parent
        is PlannedOperation.WriteTextFile -> op.parent
    }

    private fun outcomeMessage(goal: String, status: TaskRunStatus, summary: String?): String = when (status) {
        TaskRunStatus.COMPLETED -> "Done: $goal."
        TaskRunStatus.PARTIAL -> "Partly done. ${summary.orEmpty()}".trim()
        else -> "Didn't finish (${status.name.lowercase().replace('_', ' ')}). ${summary.orEmpty()} Details are in Tasks.".trim()
    }

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

    companion object {
        const val MAX_COPY_FILES = 5_000

        /** Entries a "search here" may look at before it stops and says so. */
        const val MAX_SEARCH_VISITS = 60_000

        /** Entries a folder-size count may add up before it stops and says so. */
        const val MAX_SIZE_ENTRIES = 500_000
    }
}

/** A readable name for a folder reference, without asking storage. */
internal fun FileRef.displayName(): String = when (this) {
    is FileRef.Direct -> absolutePath.trimEnd('/').substringAfterLast('/').ifBlank { "Storage" }
    is FileRef.Child -> name
    is FileRef.Saf -> android.net.Uri.decode(documentUri.substringAfterLast('/')).substringAfterLast(':').substringAfterLast('/').ifBlank { "Folder" }
}
