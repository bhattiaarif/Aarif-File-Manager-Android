package com.aarifapps.filemanager.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aarifapps.filemanager.Category
import com.aarifapps.filemanager.Kind
import com.aarifapps.filemanager.MainViewModel
import com.aarifapps.filemanager.Screen
import com.aarifapps.filemanager.StorageRepo
import com.aarifapps.filemanager.allFilesAccessFallbackIntent
import com.aarifapps.filemanager.allFilesAccessIntent
import com.aarifapps.filemanager.formatSize

@Composable
fun AppRoot(vm: MainViewModel) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(StorageRepo.hasAllFilesAccess(ctx)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val now = StorageRepo.hasAllFilesAccess(ctx)
        granted = now
        if (now) vm.reload()
    }

    if (!granted) {
        PermissionScreen(onGranted = { granted = true; vm.reload() })
        return
    }

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openDrawer: () -> Unit = { scope.launch { drawer.open() } }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && vm.canGoBack) { vm.back() }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            AppDrawer(vm) { action -> scope.launch { drawer.close() }; action() }
        },
    ) {
        when (val s = vm.current) {
            Screen.Home -> HomeScreen(vm, openDrawer)
            else -> BrowserScreen(vm, s, openDrawer)
        }
    }

    vm.progress?.let { p ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(p.title) },
            text = {
                Column {
                    if (p.total > 0) {
                        LinearProgressIndicator(
                            progress = { (p.done.toFloat() / p.total).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(p.current, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall)
                    if (p.total > 0 && p.title != "Deleting") {
                        Text("${formatSize(p.done)} of ${formatSize(p.total)}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { vm.cancelOp() }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AppDrawer(vm: MainViewModel, run: (() -> Unit) -> Unit) {
    ModalDrawerSheet(Modifier.width(300.dp)) {
        Box(
            Modifier.fillMaxWidth().background(Ocean).padding(20.dp, 28.dp, 20.dp, 20.dp),
        ) {
            Text("Aarif File Manager", color = Color.White,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        DrawerRow(Icons.Filled.Home, Ocean, "Home") { run { vm.goHome() } }
        vm.roots.forEach { root ->
            val used = (root.total - root.free).coerceAtLeast(0)
            val frac = if (root.total > 0) used.toFloat() / root.total else 0f
            DrawerRow(
                if (root.removable) Icons.Filled.SdCard else Icons.Filled.PhoneAndroid,
                Color(0xFF607D8B), root.name,
                trailing = "${(frac * 100).toInt()}%", progress = frac,
            ) { run { vm.openTop(Screen.Folder(root.path)) } }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        DrawerRow(Icons.Filled.Download, categoryColor(Category.DOWNLOADS), "Downloads") {
            run { vm.openTop(Screen.Folder(StorageRepo.downloadsPath)) }
        }
        DrawerRow(Icons.Filled.History, categoryColor(Category.RECENT), "New files") {
            run { vm.openTop(Screen.CategoryList(Category.RECENT)) }
        }
    }
}

@Composable
private fun DrawerRow(
    icon: ImageVector,
    tint: Color,
    label: String,
    trailing: String? = null,
    progress: Float? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(3.dp))
            }
        }
    }
}

@Composable
fun PermissionScreen(onGranted: () -> Unit) {
    val ctx = LocalContext.current
    val legacyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { if (StorageRepo.hasAllFilesAccess(ctx)) onGranted() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Folder, null, tint = Ocean, modifier = Modifier.size(88.dp))
            Spacer(Modifier.height(20.dp))
            Text("Aarif File Manager", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Text(
                "To show and manage all the files on your phone, Aarif File Manager needs \"All files access\". " +
                    "Your files stay on your phone: the app has no internet access and sends nothing anywhere.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(28.dp))
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try { allFilesAccessIntent(ctx)?.let { ctx.startActivity(it) } }
                    catch (e: Exception) { allFilesAccessFallbackIntent()?.let { ctx.startActivity(it) } }
                } else {
                    legacyLauncher.launch(arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    ))
                }
            }) { Text("Allow access") }
        }
    }
}

// ---------- icons and colours ----------

fun kindIcon(kind: Kind): ImageVector = when (kind) {
    Kind.FOLDER -> Icons.Filled.Folder
    Kind.IMAGE -> Icons.Filled.Image
    Kind.AUDIO -> Icons.Filled.AudioFile
    Kind.VIDEO -> Icons.Filled.Movie
    Kind.PDF -> Icons.Filled.PictureAsPdf
    Kind.DOC -> Icons.Filled.Description
    Kind.SHEET -> Icons.Filled.TableChart
    Kind.SLIDES -> Icons.Filled.Slideshow
    Kind.TEXT -> Icons.Filled.Article
    Kind.EBOOK -> Icons.Filled.MenuBook
    Kind.ARCHIVE -> Icons.Filled.FolderZip
    Kind.APK -> Icons.Filled.Android
    Kind.OTHER -> Icons.Filled.InsertDriveFile
}

fun kindColor(kind: Kind): Color = when (kind) {
    Kind.FOLDER -> Color(0xFFF2B33D)
    Kind.IMAGE -> Color(0xFF43A047)
    Kind.AUDIO -> Color(0xFFFB8C00)
    Kind.VIDEO -> Color(0xFFE53935)
    Kind.PDF -> Color(0xFFD32F2F)
    Kind.DOC -> Color(0xFF1E66C8)
    Kind.SHEET -> Color(0xFF2E7D32)
    Kind.SLIDES -> Color(0xFFE65100)
    Kind.TEXT -> Color(0xFF607D8B)
    Kind.EBOOK -> Color(0xFF6D4C41)
    Kind.ARCHIVE -> Color(0xFF8E24AA)
    Kind.APK -> Color(0xFF00897B)
    Kind.OTHER -> Color(0xFF78909C)
}

fun categoryIcon(c: Category): ImageVector = when (c) {
    Category.IMAGES -> Icons.Filled.Image
    Category.AUDIO -> Icons.Filled.MusicNote
    Category.VIDEOS -> Icons.Filled.Movie
    Category.DOCUMENTS -> Icons.Filled.Description
    Category.ARCHIVES -> Icons.Filled.FolderZip
    Category.APKS -> Icons.Filled.Android
    Category.DOWNLOADS -> Icons.Filled.Download
    Category.RECENT -> Icons.Filled.History
}

fun categoryColor(c: Category): Color = when (c) {
    Category.IMAGES -> Color(0xFF43A047)
    Category.AUDIO -> Color(0xFFFB8C00)
    Category.VIDEOS -> Color(0xFFE53935)
    Category.DOCUMENTS -> Color(0xFF1E88E5)
    Category.ARCHIVES -> Color(0xFF8E24AA)
    Category.APKS -> Color(0xFF00897B)
    Category.DOWNLOADS -> Color(0xFF3949AB)
    Category.RECENT -> Color(0xFF6D4C41)
}

// ---------- dialogs ----------

@Composable
fun NameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    selectBaseName: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val end = if (selectBaseName && initial.lastIndexOf('.') > 0) initial.lastIndexOf('.') else initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, end))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(value.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(value.text) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
