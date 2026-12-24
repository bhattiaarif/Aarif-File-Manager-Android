package com.aarifapps.filemanager.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aarifapps.filemanager.Category
import com.aarifapps.filemanager.FileItem
import com.aarifapps.filemanager.FolderGroup
import com.aarifapps.filemanager.Kind
import com.aarifapps.filemanager.MainViewModel
import com.aarifapps.filemanager.Screen
import com.aarifapps.filemanager.StorageRepo
import com.aarifapps.filemanager.ViewMode
import com.aarifapps.filemanager.formatDate
import com.aarifapps.filemanager.formatDateTime
import com.aarifapps.filemanager.formatSize
import com.aarifapps.filemanager.openFile
import com.aarifapps.filemanager.openWith
import com.aarifapps.filemanager.shareFiles
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: MainViewModel, screen: Screen, openDrawer: () -> Unit) {
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snack.showSnackbar(it); vm.message = null }
    }

    var showOpts by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameItem by remember { mutableStateOf<FileItem?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var propsItem by remember { mutableStateOf<FileItem?>(null) }

    val opts = vm.currentOpts
    val items = vm.visibleItems
    val selecting = vm.selection.isNotEmpty()

    val onItemClick: (FileItem) -> Unit = { item ->
        when {
            selecting -> vm.toggleSelect(item.path)
            item.isDir -> vm.open(Screen.Folder(item.path))
            else -> openFile(ctx, item.file)
        }
    }
    val onItemLong: (FileItem) -> Unit = { vm.toggleSelect(it.path) }

    Scaffold(
        topBar = {
            when {
                selecting -> SelectionTopBar(vm, items.size)
                vm.searchQuery != null -> SearchTopBar(vm, screen)
                else -> NormalTopBar(vm, screen, openDrawer,
                    onOptions = { showOpts = true }, onNewFolder = { showNewFolder = true })
            }
        },
        bottomBar = {
            val clip = vm.clipboard
            when {
                selecting -> SelectionBottomBar(
                    vm = vm,
                    onRename = { renameItem = vm.selectedItems().firstOrNull() },
                    onDelete = { confirmDelete = true },
                    onShare = { shareFiles(ctx, vm.selectedItems().map { it.file }) },
                    onOpenWith = { vm.selectedItems().firstOrNull()?.let { openWith(ctx, it.file) } },
                    onProperties = { propsItem = vm.selectedItems().firstOrNull() },
                )
                clip != null && screen is Screen.Folder -> PasteBar(
                    count = clip.paths.size, cut = clip.cut,
                    onCancel = { vm.clearClipboard() }, onPaste = { vm.paste() },
                )
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (vm.searchQuery == null) Breadcrumbs(vm, screen)
            HorizontalDivider()
            if (vm.loading || vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth())
            val isNewFiles = screen is Screen.CategoryList && screen.category == Category.RECENT &&
                vm.searchQuery.isNullOrBlank()
            when {
                vm.showsAlbums && screen is Screen.CategoryList ->
                    AlbumsView(vm.visibleGroups, screen.category, opts.mode, vm.loading) {
                        vm.open(Screen.Album(screen.category, it.path))
                    }
                isNewFiles -> NewFilesView(items, vm.selection, vm.loading, onItemClick, onItemLong)
                else -> FilesView(
                    items = items,
                    mode = opts.mode,
                    selection = vm.selection,
                    showPath = screen !is Screen.Folder || !vm.searchQuery.isNullOrBlank(),
                    loading = vm.loading || vm.searching,
                    emptyText = if (!vm.searchQuery.isNullOrBlank()) "No matching files" else "This folder is empty",
                    onClick = onItemClick,
                    onLongClick = onItemLong,
                )
            }
        }
    }

    if (showOpts) ViewOptionsSheet(vm) { showOpts = false }
    if (showNewFolder) NameDialog("New folder", "", "Create", false, { showNewFolder = false }) {
        showNewFolder = false; vm.newFolder(it)
    }
    renameItem?.let { item ->
        NameDialog("Rename", item.name, "Rename", !item.isDir, { renameItem = null }) {
            renameItem = null; vm.rename(item, it)
        }
    }
    if (confirmDelete) {
        val n = vm.selection.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete") },
            text = { Text("Delete $n item${if (n > 1) "s" else ""} permanently? This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteSelection() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    propsItem?.let { PropertiesDialog(it) { propsItem = null } }
}

// ---------- top bars ----------

private fun screenTitle(vm: MainViewModel, s: Screen): String = when (s) {
    Screen.Home -> "Aarif File Manager"
    is Screen.Folder -> vm.roots.firstOrNull { it.path == s.path }
        ?.let { if (it.removable) it.name else "Main storage" }
        ?: File(s.path).name.ifEmpty { s.path }
    is Screen.CategoryList -> s.category.label
    is Screen.Album -> s.folder.substringAfterLast('/')
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NormalTopBar(
    vm: MainViewModel,
    screen: Screen,
    openDrawer: () -> Unit,
    onOptions: () -> Unit,
    onNewFolder: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = { Text(screenTitle(vm, screen), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton(onClick = openDrawer) { Icon(Icons.Filled.Menu, "Menu") } },
        actions = {
            IconButton(onClick = { vm.openSearch() }) { Icon(Icons.Filled.Search, "Search") }
            IconButton(onClick = onOptions) { Icon(Icons.Filled.Tune, "View and sort") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (screen is Screen.Folder) {
                        DropdownMenuItem(
                            text = { Text("New folder") },
                            leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) },
                            onClick = { menu = false; onNewFolder() },
                        )
                    }
                    DropdownMenuItem(text = { Text("Refresh") }, onClick = { menu = false; vm.reload() })
                    DropdownMenuItem(text = { Text("Home") }, onClick = { menu = false; vm.goHome() })
                }
            }
        },
        colors = aarifBarColors(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(vm: MainViewModel, total: Int) {
    TopAppBar(
        title = { Text("${vm.selection.size}/$total") },
        navigationIcon = { IconButton(onClick = { vm.clearSelection() }) { Icon(Icons.Filled.Close, "Cancel") } },
        actions = {
            IconButton(onClick = { vm.selectAll() }) { Icon(Icons.Filled.SelectAll, "Select all") }
            IconButton(onClick = { vm.selectRange() }) { Icon(Icons.Filled.UnfoldMore, "Select everything between") }
        },
        colors = aarifBarColors(selection = true),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(vm: MainViewModel, screen: Screen) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val where = when (screen) {
        is Screen.Folder -> "Search in ${screenTitle(vm, screen)}"
        else -> "Search ${screenTitle(vm, screen)}"
    }
    TopAppBar(
        title = {
            Box(contentAlignment = Alignment.CenterStart) {
                if (vm.searchQuery.isNullOrEmpty()) {
                    Text(where, color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp, maxLines = 1)
                }
                BasicTextField(
                    value = vm.searchQuery.orEmpty(),
                    onValueChange = { vm.updateSearch(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = { vm.closeSearch() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close search") }
        },
        actions = {
            if (!vm.searchQuery.isNullOrEmpty()) {
                IconButton(onClick = { vm.updateSearch("") }) { Icon(Icons.Filled.Close, "Clear") }
            }
        },
        colors = aarifBarColors(),
    )
}

// ---------- breadcrumbs ----------

@Composable
private fun Breadcrumbs(vm: MainViewModel, screen: Screen) {
    val scroll = rememberScrollState()
    LaunchedEffect(screen) {
        androidx.compose.runtime.snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) }
    }
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { vm.goHome() }) { Icon(Icons.Filled.Home, "Home", tint = Color(0xFFE53935)) }
        Row(
            Modifier.weight(1f).horizontalScroll(scroll),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (screen) {
                is Screen.Folder -> {
                    val root = vm.roots.firstOrNull { screen.path == it.path || screen.path.startsWith(it.path + "/") }
                    val rootPath = root?.path ?: "/"
                    val rootLabel = root?.let { if (it.removable) it.name else "Main storage" } ?: "Device"
                    Crumb(rootLabel, isLast = screen.path == rootPath) { vm.goToPath(rootPath) }
                    var acc = rootPath.trimEnd('/')
                    val rest = screen.path.removePrefix(rootPath).trim('/')
                    if (rest.isNotEmpty()) {
                        val parts = rest.split('/')
                        parts.forEachIndexed { i, part ->
                            acc = "$acc/$part"
                            val target = acc
                            Crumb(part, isLast = i == parts.lastIndex) { vm.goToPath(target) }
                        }
                    }
                }
                is Screen.CategoryList -> {
                    Chevron(); CrumbIcon(categoryIcon(screen.category), categoryColor(screen.category))
                    Text(screen.category.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
                is Screen.Album -> {
                    Chevron()
                    Row(
                        Modifier.clip(RoundedCornerShape(6.dp)).clickable { vm.back() }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CrumbIcon(categoryIcon(screen.category), categoryColor(screen.category))
                        Text(screen.category.label, style = MaterialTheme.typography.bodyMedium)
                    }
                    Crumb(screen.folder.substringAfterLast('/'), isLast = true) {}
                }
                Screen.Home -> {}
            }
        }
        // Right side: storage use at a storage root, or CLEAR in New files.
        when {
            screen is Screen.Folder -> vm.roots.firstOrNull { it.path == screen.path }?.let { root ->
                val pct = if (root.total > 0) ((root.total - root.free) * 100 / root.total) else 0
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text("$pct% USED", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
            screen is Screen.CategoryList && screen.category == Category.RECENT ->
                OutlinedButton(onClick = { vm.clearNewFiles() }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text("CLEAR")
                }
        }
    }
}

@Composable
private fun Chevron() {
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
}

@Composable
private fun CrumbIcon(icon: ImageVector, color: Color) {
    Icon(icon, null, tint = color, modifier = Modifier.padding(horizontal = 4.dp).size(22.dp))
}

@Composable
private fun Crumb(label: String, isLast: Boolean, onClick: () -> Unit) {
    Chevron()
    Text(
        label,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
        color = if (isLast) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

// ---------- file lists ----------

@Composable
private fun EmptyText(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun FilesView(
    items: List<FileItem>,
    mode: ViewMode,
    selection: Set<String>,
    showPath: Boolean,
    loading: Boolean,
    emptyText: String,
    onClick: (FileItem) -> Unit,
    onLongClick: (FileItem) -> Unit,
) {
    if (items.isEmpty()) {
        if (!loading) EmptyText(emptyText)
        return
    }
    if (mode == ViewMode.GRID) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            contentPadding = PaddingValues(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(items, key = { it.path }) { item ->
                FileGridCell(item, item.path in selection, { onClick(item) }, { onLongClick(item) })
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            items(items, key = { it.path }) { item ->
                FileRow(item, item.path in selection, showPath, { onClick(item) }, { onLongClick(item) })
            }
        }
    }
}

@Composable
private fun NewFilesView(
    items: List<FileItem>,
    selection: Set<String>,
    loading: Boolean,
    onClick: (FileItem) -> Unit,
    onLongClick: (FileItem) -> Unit,
) {
    if (items.isEmpty()) {
        if (!loading) EmptyText("No new files since the last time you tapped CLEAR")
        return
    }
    val byDay = items.groupBy { formatDate(it.modified) }
    LazyColumn(Modifier.fillMaxSize()) {
        byDay.forEach { (day, files) ->
            item(key = "h:$day") {
                Text(
                    day,
                    color = Ocean,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            items(files, key = { it.path }) { item ->
                FileRow(item, item.path in selection, true, { onClick(item) }, { onLongClick(item) })
            }
        }
    }
}

@Composable
fun FileThumb(item: FileItem, size: androidx.compose.ui.unit.Dp) {
    val kind = item.kind
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(kindIcon(kind), null, tint = kindColor(kind), modifier = Modifier.size(size * 0.82f))
        if (kind == Kind.IMAGE || kind == Kind.VIDEO) {
            AsyncImage(
                model = item.file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(RoundedCornerShape(6.dp)),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    item: FileItem,
    selected: Boolean,
    showPath: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            FileThumb(item, 46.dp)
            if (selected) {
                Icon(Icons.Filled.CheckCircle, null, tint = Ocean,
                    modifier = Modifier.align(Alignment.BottomEnd).size(18.dp)
                        .background(Color.White, CircleShape))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (showPath) {
                Text(
                    shortPath(item.path.substringBeforeLast('/')),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Row {
                Text(
                    if (item.isDir) "${item.childCount} item${if (item.childCount == 1) "" else "s"}" else formatSize(item.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatDate(item.modified),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCell(item: FileItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier.padding(4.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            val kind = item.kind
            if (kind == Kind.IMAGE || kind == Kind.VIDEO) {
                Icon(kindIcon(kind), null, tint = kindColor(kind), modifier = Modifier.size(48.dp))
                AsyncImage(
                    model = item.file, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)),
                )
            } else {
                Icon(kindIcon(kind), null, tint = kindColor(kind), modifier = Modifier.size(64.dp))
            }
            if (selected) {
                Icon(Icons.Filled.CheckCircle, null, tint = Ocean,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp)
                        .background(Color.White, CircleShape))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(item.name, style = MaterialTheme.typography.bodySmall, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

private fun shortPath(path: String): String {
    val internal = StorageRepo.internalPath
    return when {
        path == internal -> "Main storage"
        path.startsWith("$internal/") -> "Main storage/" + path.removePrefix("$internal/")
        else -> path
    }
}

// ---------- albums ----------

@Composable
private fun AlbumsView(
    groups: List<FolderGroup>,
    category: Category,
    mode: ViewMode,
    loading: Boolean,
    onOpen: (FolderGroup) -> Unit,
) {
    if (groups.isEmpty()) {
        if (!loading) EmptyText("No ${category.label.lowercase()} found")
        return
    }
    if (mode == ViewMode.GRID) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            contentPadding = PaddingValues(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(groups, key = { it.path }) { g ->
                Column(
                    Modifier.padding(4.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen(g) }.padding(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(categoryIcon(category), null, tint = categoryColor(category), modifier = Modifier.size(44.dp))
                        if (category == Category.IMAGES || category == Category.VIDEOS) {
                            AsyncImage(model = File(g.cover), contentDescription = null,
                                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("${g.name} (${g.count})", style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            items(groups, key = { it.path }) { g ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(g) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(6.dp))
                            .background(categoryColor(category).copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(categoryIcon(category), null, tint = categoryColor(category), modifier = Modifier.size(28.dp))
                        if (category == Category.IMAGES || category == Category.VIDEOS) {
                            AsyncImage(model = File(g.cover), contentDescription = null,
                                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatSize(g.size), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("(${g.count})", style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------- bottom bars ----------

@Composable
private fun SelectionBottomBar(
    vm: MainViewModel,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onOpenWith: () -> Unit,
    onProperties: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    val single = vm.selection.size == 1
    val singleFile = single && vm.selectedItems().firstOrNull()?.isDir == false
    Surface(color = OceanDark, contentColor = Color.White) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp)) {
            val w = Modifier.weight(1f)
            BarAction(Icons.Filled.ContentCopy, "Copy", w) { vm.copySelection(cut = false) }
            BarAction(Icons.Filled.DriveFileMove, "Move", w) { vm.copySelection(cut = true) }
            BarAction(Icons.Filled.DriveFileRenameOutline, "Rename", w, enabled = single, onClick = onRename)
            BarAction(Icons.Filled.Delete, "Delete", w, onClick = onDelete)
            Box(Modifier.weight(1f)) {
                BarAction(Icons.Filled.MoreVert, "More", Modifier) { more = true }
                DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                    DropdownMenuItem(text = { Text("Share") }, onClick = { more = false; onShare() })
                    if (singleFile) DropdownMenuItem(text = { Text("Open with") }, onClick = { more = false; onOpenWith() })
                    if (single) DropdownMenuItem(text = { Text("Properties") }, onClick = { more = false; onProperties() })
                }
            }
        }
    }
}

@Composable
private fun BarAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        modifier.fillMaxSize().clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        val alpha = if (enabled) 1f else 0.4f
        Icon(icon, label, tint = Color.White.copy(alpha = alpha))
        Text(label, fontSize = 12.sp, color = Color.White.copy(alpha = alpha))
    }
}

@Composable
private fun PasteBar(count: Int, cut: Boolean, onCancel: () -> Unit, onPaste: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 6.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$count item${if (count > 1) "s" else ""} to ${if (cut) "move" else "copy"}",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.width(6.dp))
            Button(onClick = onPaste) { Text(if (cut) "Move here" else "Paste here") }
        }
    }
}
