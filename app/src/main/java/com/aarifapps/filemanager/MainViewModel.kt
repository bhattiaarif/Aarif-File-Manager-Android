package com.aarifapps.filemanager

import android.app.Application
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx: Context get() = getApplication()
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()

    var roots by mutableStateOf(emptyList<StorageRoot>()); private set
    val stats = mutableStateMapOf<Category, CategoryStat>()

    /** Cache of category files so opening an album needs no new query. */
    private val categoryCache = mutableMapOf<Category, List<FileItem>>()

    private var rawItems by mutableStateOf(emptyList<FileItem>())
    var groups by mutableStateOf(emptyList<FolderGroup>()); private set
    var loading by mutableStateOf(false); private set

    var selection by mutableStateOf(emptySet<String>()); private set
    var clipboard by mutableStateOf<Clip?>(null); private set

    var showHidden by mutableStateOf(prefs.getBoolean("showHidden", false)); private set
    var foldersFirst by mutableStateOf(prefs.getBoolean("foldersFirst", true)); private set

    /** Bumped when view options change so the UI re-reads them. */
    private var optsVersion by mutableIntStateOf(0)

    /** "New files" shows files changed after this time; CLEAR moves it to now. */
    private var newSince: Long
        get() = prefs.getLong("newSince", System.currentTimeMillis() - 7L * 24 * 3600 * 1000)
        set(v) { prefs.edit().putLong("newSince", v).apply() }

    /** null = search closed, "" = search open with nothing typed */
    var searchQuery by mutableStateOf<String?>(null); private set
    private var searchHits by mutableStateOf(emptyList<FileItem>())
    var searching by mutableStateOf(false); private set

    var progress by mutableStateOf<OpProgress?>(null); private set
    var message by mutableStateOf<String?>(null)

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var opJob: Job? = null

    init {
        if (!prefs.contains("newSince")) newSince = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
    }

    // ---------- view options (per folder, or for all folders) ----------

    private fun optsKey(s: Screen): String = when (s) {
        Screen.Home -> "home"
        is Screen.Folder -> "f:" + s.path
        is Screen.CategoryList -> "c:" + s.category.name
        is Screen.Album -> "a:" + s.category.name
    }

    private fun defaultMode(s: Screen): ViewMode = when (s) {
        is Screen.Album -> if (s.category == Category.IMAGES || s.category == Category.VIDEOS) ViewMode.GRID else ViewMode.LIST
        is Screen.CategoryList -> if (s.category == Category.IMAGES || s.category == Category.VIDEOS) ViewMode.GRID else ViewMode.LIST
        else -> ViewMode.LIST
    }

    fun optsFor(s: Screen): ViewOpts {
        val version = optsVersion // read so the UI updates when options change
        if (version < 0) return ViewOpts(ViewMode.LIST, SortBy.NAME, true)
        val key = optsKey(s)
        val own = prefs.getString("vo:$key", null)
        val global = prefs.getString("vo:global", null)
        val src = own ?: global
        val parsed = src?.split("|")?.takeIf { it.size == 3 }?.let {
            runCatching { ViewOpts(ViewMode.valueOf(it[0]), SortBy.valueOf(it[1]), it[2] == "1") }.getOrNull()
        }
        val base = parsed ?: ViewOpts(ViewMode.LIST, SortBy.NAME, true)
        // Photo and video albums open as a grid unless the user chose otherwise for them.
        return if (own == null && (s is Screen.Album || s is Screen.CategoryList)) base.copy(mode = defaultMode(s)) else base
    }

    val currentOpts: ViewOpts get() = optsFor(current)

    fun setOpts(opts: ViewOpts, applyToAll: Boolean, folders: Boolean) {
        val v = "${opts.mode.name}|${opts.sortBy.name}|${if (opts.ascending) "1" else "0"}"
        val e = prefs.edit()
        if (applyToAll) {
            e.putString("vo:global", v)
            prefs.all.keys.filter { it.startsWith("vo:") && it != "vo:global" }.forEach { e.remove(it) }
        } else {
            e.putString("vo:" + optsKey(current), v)
        }
        e.putBoolean("foldersFirst", folders).apply()
        foldersFirst = folders
        optsVersion++
    }

    fun toggleHidden() {
        showHidden = !showHidden
        prefs.edit().putBoolean("showHidden", showHidden).apply()
        categoryCache.clear()
        reload()
    }

    // ---------- what the screen shows ----------

    val visibleItems: List<FileItem> by derivedStateOf {
        val q = searchQuery
        val base = if (q.isNullOrBlank()) rawItems else searchHits
        sorted(base, optsFor(current))
    }

    val visibleGroups: List<FolderGroup> by derivedStateOf {
        val o = optsFor(current)
        val q = searchQuery
        val list = if (q.isNullOrBlank()) groups else groups.filter { it.name.contains(q, ignoreCase = true) }
        val cmp: Comparator<FolderGroup> = when (o.sortBy) {
            SortBy.NAME, SortBy.TYPE -> compareBy<FolderGroup, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
            SortBy.DATE -> compareBy<FolderGroup> { it.latest }
            SortBy.SIZE -> compareBy<FolderGroup> { it.size }
        }
        list.sortedWith(if (o.ascending) cmp else cmp.reversed())
    }

    /** Images, Audio, Videos and Documents open as a list of albums. */
    val showsAlbums: Boolean
        get() {
            val s = current
            return s is Screen.CategoryList && s.category != Category.RECENT && s.category != Category.DOWNLOADS &&
                searchQuery.isNullOrBlank()
        }

    val canGoBack: Boolean get() = selection.isNotEmpty() || searchQuery != null || stack.size > 1

    private fun sorted(list: List<FileItem>, o: ViewOpts): List<FileItem> {
        val s = current
        if (s is Screen.CategoryList && s.category == Category.RECENT && searchQuery.isNullOrBlank()) {
            return list.sortedByDescending { it.modified }
        }
        val byName = compareBy<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        val base: Comparator<FileItem> = when (o.sortBy) {
            SortBy.NAME -> byName
            SortBy.DATE -> compareBy<FileItem> { it.modified }.then(byName)
            SortBy.SIZE -> compareBy<FileItem> { if (it.isDir) it.childCount.toLong() else it.size }.then(byName)
            SortBy.TYPE -> compareBy<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { extOf(it.name) }.then(byName)
        }
        val ordered = if (o.ascending) base else base.reversed()
        return if (foldersFirst) list.sortedWith(compareBy<FileItem> { !it.isDir }.then(ordered))
        else list.sortedWith(ordered)
    }

    // ---------- navigation ----------

    fun open(screen: Screen) {
        selection = emptySet()
        closeSearch()
        rawItems = emptyList()
        groups = emptyList()
        stack.add(screen)
        reload()
    }

    /** Jumps straight to a top-level place, replacing everything above Home. */
    fun openTop(screen: Screen) {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        open(screen)
    }

    fun goHome() {
        selection = emptySet()
        closeSearch()
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        reload()
    }

    fun back(): Boolean {
        when {
            selection.isNotEmpty() -> selection = emptySet()
            searchQuery != null -> closeSearch()
            stack.size > 1 -> {
                stack.removeAt(stack.lastIndex)
                rawItems = emptyList()
                reload()
            }
            else -> return false
        }
        return true
    }

    /** Breadcrumb tap: show a parent folder of the current one. */
    fun goToPath(path: String) {
        val idx = stack.indexOfLast { it is Screen.Folder && it.path == path }
        selection = emptySet(); closeSearch(); rawItems = emptyList()
        if (idx >= 0) {
            while (stack.size > idx + 1) stack.removeAt(stack.lastIndex)
        } else {
            while (stack.size > 1 && stack.last() is Screen.Folder) stack.removeAt(stack.lastIndex)
            stack.add(Screen.Folder(path))
        }
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        val s = current
        loadJob = viewModelScope.launch {
            loading = true
            try {
                when (s) {
                    Screen.Home -> {
                        roots = withContext(Dispatchers.IO) { StorageRepo.roots(ctx) }
                        rawItems = emptyList()
                        loading = false
                        categoryCache.clear()
                        for (c in Category.entries) {
                            stats[c] = withContext(Dispatchers.IO) { StorageRepo.stat(ctx, c, showHidden, newSince) }
                        }
                    }
                    is Screen.Folder -> {
                        if (roots.isEmpty()) roots = withContext(Dispatchers.IO) { StorageRepo.roots(ctx) }
                        rawItems = withContext(Dispatchers.IO) { StorageRepo.list(File(s.path), showHidden) }
                    }
                    is Screen.CategoryList -> {
                        val files = withContext(Dispatchers.IO) {
                            StorageRepo.category(ctx, s.category, showHidden, newSince)
                        }
                        categoryCache[s.category] = files
                        rawItems = files
                        groups = withContext(Dispatchers.Default) { StorageRepo.groupByFolder(files) }
                    }
                    is Screen.Album -> {
                        val files = categoryCache[s.category] ?: withContext(Dispatchers.IO) {
                            StorageRepo.category(ctx, s.category, showHidden, newSince)
                        }.also { categoryCache[s.category] = it }
                        rawItems = files.filter { it.path.substringBeforeLast('/') == s.folder && File(it.path).exists() }
                    }
                }
            } finally {
                loading = false
            }
            if (!searchQuery.isNullOrBlank()) runSearch()
        }
    }

    fun clearNewFiles() {
        newSince = System.currentTimeMillis()
        categoryCache.remove(Category.RECENT)
        reload()
    }

    // ---------- selection ----------

    fun toggleSelect(path: String) {
        selection = if (path in selection) selection - path else selection + path
    }

    fun selectAll() {
        val all = visibleItems.map { it.path }.toSet()
        selection = if (selection.size == all.size) emptySet() else all
    }

    /** Selects everything between the first and last selected item. */
    fun selectRange() {
        val list = visibleItems
        val idx = list.indices.filter { list[it].path in selection }
        if (idx.size < 2) { message = "Select a first and a last item, then tap this to select everything between them"; return }
        selection = selection + list.subList(idx.first(), idx.last() + 1).map { it.path }
    }

    fun clearSelection() { selection = emptySet() }

    fun selectedItems(): List<FileItem> = visibleItems.filter { it.path in selection }

    // ---------- clipboard ----------

    fun copySelection(cut: Boolean) {
        if (selection.isEmpty()) return
        val n = selection.size
        clipboard = Clip(selection.toList(), cut)
        selection = emptySet()
        message = "$n item${if (n > 1) "s" else ""} ready to ${if (cut) "move" else "copy"}. Open the folder you want, then tap Paste."
    }

    fun clearClipboard() { clipboard = null }

    fun paste() {
        val dest = (current as? Screen.Folder)?.path ?: return
        val clip = clipboard ?: return
        val files = clip.paths.map { File(it) }
        runOp(if (clip.cut) "Moving" else "Copying") { report ->
            FileOps.transfer(files, File(dest), clip.cut, report)
        }
        if (clip.cut) clipboard = null
    }

    // ---------- operations ----------

    fun deleteSelection() {
        val files = selection.map { File(it) }
        selection = emptySet()
        runOp("Deleting") { report -> FileOps.delete(files, report) }
    }

    fun rename(item: FileItem, newName: String) {
        val name = newName.trim()
        val err = validateName(name)
        if (err != null) { message = err; return }
        if (name == item.name) return
        val target = File(item.file.parentFile, name)
        if (target.exists()) { message = "\"$name\" already exists"; return }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { item.file.renameTo(target) }
            if (ok) {
                scan(listOf(item.path, target.absolutePath))
                selection = emptySet()
                categoryCache.clear()
                message = "Renamed"
            } else message = "Couldn't rename"
            reload()
        }
    }

    fun newFolder(name: String) {
        val dir = (current as? Screen.Folder)?.path ?: return
        val n = name.trim()
        val err = validateName(n)
        if (err != null) { message = err; return }
        val f = File(dir, n)
        if (f.exists()) { message = "\"$n\" already exists"; return }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { f.mkdirs() }
            message = if (ok) "Folder created" else "Couldn't create folder"
            reload()
        }
    }

    private fun validateName(name: String): String? = when {
        name.isEmpty() -> "Name can't be empty"
        name == "." || name == ".." -> "That name isn't allowed"
        name.any { it in "/\\:*?\"<>|" } -> "A name can't contain / \\ : * ? \" < > |"
        else -> null
    }

    fun cancelOp() { opJob?.cancel() }

    private fun runOp(title: String, block: suspend (Reporter) -> OpResult) {
        if (opJob?.isActive == true) { message = "Please wait for the current task to finish"; return }
        opJob = viewModelScope.launch {
            progress = OpProgress(title, 0, 0, "")
            try {
                val result = withContext(Dispatchers.IO) {
                    block { done, total, name -> progress = OpProgress(title, done, total, name) }
                }
                scan(result.touched)
                message = when {
                    result.errors.isEmpty() -> "$title done"
                    result.errors.size == 1 -> result.errors[0]
                    else -> "${result.errors[0]} (and ${result.errors.size - 1} more problems)"
                }
            } catch (e: CancellationException) {
                message = "Cancelled"
            } finally {
                progress = null
                categoryCache.clear()
                reload()
            }
        }
    }

    /** Keeps gallery and music apps in step on Android 10 and older (newer Android does this itself). */
    private fun scan(paths: List<String>) {
        if (paths.isEmpty() || Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return
        try {
            MediaScannerConnection.scanFile(ctx, paths.take(500).toTypedArray(), null, null)
        } catch (_: Exception) { }
    }

    // ---------- search ----------

    fun openSearch() { if (searchQuery == null) searchQuery = "" }

    fun searchFromHome() {
        openTop(Screen.Folder(StorageRepo.internalPath))
        openSearch()
    }

    fun closeSearch() {
        searchJob?.cancel()
        searchQuery = null
        searchHits = emptyList()
        searching = false
    }

    fun updateSearch(q: String) {
        searchQuery = q
        runSearch()
    }

    private fun runSearch() {
        searchJob?.cancel()
        val q = searchQuery?.trim().orEmpty()
        if (q.isEmpty()) { searchHits = emptyList(); searching = false; return }
        val s = current
        searchJob = viewModelScope.launch {
            delay(300)
            searching = true
            try {
                searchHits = when (s) {
                    is Screen.Folder -> withContext(Dispatchers.IO) { StorageRepo.search(File(s.path), q, showHidden) }
                    else -> rawItems.filter { it.name.contains(q, ignoreCase = true) }
                }
            } finally {
                searching = false
            }
        }
    }
}
