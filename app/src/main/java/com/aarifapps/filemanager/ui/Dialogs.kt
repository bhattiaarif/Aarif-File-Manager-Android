package com.aarifapps.filemanager.ui

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aarifapps.filemanager.FileItem
import com.aarifapps.filemanager.Kind
import com.aarifapps.filemanager.MainViewModel
import com.aarifapps.filemanager.SortBy
import com.aarifapps.filemanager.StorageRepo
import com.aarifapps.filemanager.ViewMode
import com.aarifapps.filemanager.ViewOpts
import com.aarifapps.filemanager.extOf
import com.aarifapps.filemanager.formatDateTime
import com.aarifapps.filemanager.formatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale

// ---------- view & sort sheet ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewOptionsSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val start = vm.currentOpts
    var mode by remember { mutableStateOf(start.mode) }
    var sortBy by remember { mutableStateOf(start.sortBy) }
    var asc by remember { mutableStateOf(start.ascending) }
    var folders by remember { mutableStateOf(vm.foldersFirst) }
    var applyAll by remember { mutableStateOf(false) }

    fun save() = vm.setOpts(ViewOpts(mode, sortBy, asc), applyAll, folders)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            CheckRow("Apply to all folders", applyAll) { applyAll = it; save() }
            HorizontalDivider()

            SheetSection("View")
            Row(Modifier.padding(horizontal = 8.dp)) {
                ModeOption(Icons.Filled.ViewList, "List", mode == ViewMode.LIST) { mode = ViewMode.LIST; save() }
                Spacer(Modifier.width(16.dp))
                ModeOption(Icons.Filled.GridView, "Grid", mode == ViewMode.GRID) { mode = ViewMode.GRID; save() }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp))

            SheetSection("Sort")
            SortBy.entries.forEach { by ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        if (sortBy == by) asc = !asc else sortBy = by
                        save()
                    }.padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = sortBy == by, onClick = null)
                    Spacer(Modifier.width(12.dp))
                    Text(by.label, modifier = Modifier.weight(1f))
                    if (sortBy == by) {
                        Text(if (asc) "▲ Ascending" else "▼ Descending",
                            style = MaterialTheme.typography.bodySmall, color = Ocean)
                    }
                }
            }
            Text(
                "Tap the selected sort again to switch between ascending and descending.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            CheckRow("Folders first", folders) { folders = it; save() }
            HorizontalDivider()

            SheetSection("Others")
            CheckRow("Show hidden files", vm.showHidden) { vm.toggleHidden() }
        }
    }
}

@Composable
private fun SheetSection(title: String) {
    Text(title, color = Ocean, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp))
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ModeOption(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(6.dp))
        Icon(icon, null)
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

// ---------- properties ----------

@Composable
fun PropertiesDialog(item: FileItem, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var folderInfo by remember { mutableStateOf<Triple<Long, Int, Int>?>(null) }
    var media by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var sums by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var calculating by remember { mutableStateOf(false) }

    LaunchedEffect(item.path) {
        if (item.isDir) folderInfo = withContext(Dispatchers.IO) { StorageRepo.folderInfo(item.file) }
        else media = withContext(Dispatchers.IO) { mediaInfo(item) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileThumb(item, 40.dp)
                Spacer(Modifier.width(12.dp))
                Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            SelectionContainer {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    PropRow("Type", if (item.isDir) "Folder" else extOf(item.name).uppercase(Locale.ROOT).ifEmpty { "File" } + " file")
                    if (item.isDir) {
                        val fi = folderInfo
                        if (fi == null) PropRow("Size", "Calculating…")
                        else {
                            PropRow("Size", sizeWithBytes(fi.first))
                            PropRow("Contains", "${fi.second} files, ${fi.third} folders")
                        }
                    } else {
                        PropRow("Size", sizeWithBytes(item.size))
                    }
                    PropRow("Modified", formatDateTime(item.modified))
                    PropRow("Path", item.path)
                    val f = item.file
                    PropRow("Permissions", listOfNotNull(
                        if (f.canRead()) "Read" else null,
                        if (f.canWrite()) "Write" else null,
                    ).joinToString(" ").ifEmpty { "None" })
                    media.forEach { (k, v) -> PropRow(k, v) }
                    if (!item.isDir) {
                        Spacer(Modifier.height(8.dp))
                        val s = sums
                        when {
                            s != null -> s.forEach { (k, v) -> PropRow(k, v) }
                            calculating -> Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.padding(4.dp).width(20.dp).height(20.dp), strokeWidth = 2.dp)
                                Text("  Calculating checksums…", style = MaterialTheme.typography.bodySmall)
                            }
                            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Checksums", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(100.dp))
                                OutlinedButton(onClick = {
                                    calculating = true
                                    scope.launch {
                                        sums = withContext(Dispatchers.IO) { checksums(item) }
                                        calculating = false
                                    }
                                }) { Text("CALCULATE") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

@Composable
private fun PropRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(100.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

private fun sizeWithBytes(bytes: Long): String =
    "${formatSize(bytes)} (${NumberFormat.getIntegerInstance(Locale.US).format(bytes)} bytes)"

private fun mediaInfo(item: FileItem): List<Pair<String, String>> {
    val out = mutableListOf<Pair<String, String>>()
    try {
        when (item.kind) {
            Kind.IMAGE -> {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(item.path, o)
                if (o.outWidth > 0) out += "Resolution" to "${o.outWidth} x ${o.outHeight}"
            }
            Kind.VIDEO, Kind.AUDIO -> {
                val r = MediaMetadataRetriever()
                try {
                    r.setDataSource(item.path)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                        out += "Duration" to formatDuration(it)
                    }
                    if (item.kind == Kind.VIDEO) {
                        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        if (w != null && h != null) out += "Resolution" to "$w x $h"
                    } else {
                        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { out += "Artist" to it }
                        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { out += "Album" to it }
                    }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let {
                        out += "Bitrate" to "${it / 1000} kbps"
                    }
                } finally {
                    r.release()
                }
            }
            else -> {}
        }
    } catch (_: Exception) { }
    return out
}

private fun formatDuration(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
    else String.format(Locale.US, "%d:%02d", m, sec)
}

private fun checksums(item: FileItem): List<Pair<String, String>> {
    val md5 = MessageDigest.getInstance("MD5")
    val sha1 = MessageDigest.getInstance("SHA-1")
    val sha256 = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(256 * 1024)
    FileInputStream(item.file).use { input ->
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md5.update(buf, 0, n); sha1.update(buf, 0, n); sha256.update(buf, 0, n)
        }
    }
    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    return listOf("MD5" to hex(md5.digest()), "SHA-1" to hex(sha1.digest()), "SHA-256" to hex(sha256.digest()))
}
