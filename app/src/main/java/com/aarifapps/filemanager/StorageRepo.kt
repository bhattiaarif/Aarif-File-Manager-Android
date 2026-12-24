package com.aarifapps.filemanager

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

object StorageRepo {

    fun hasAllFilesAccess(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    val internalPath: String get() = Environment.getExternalStorageDirectory().absolutePath

    val downloadsPath: String
        get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath

    fun roots(ctx: Context): List<StorageRoot> {
        val result = mutableListOf<StorageRoot>()
        result += rootFor("Internal storage", internalPath, removable = false)
        // SD cards and USB drives: their app folder looks like /storage/XXXX-XXXX/Android/data/<pkg>/files
        ctx.getExternalFilesDirs(null).drop(1).filterNotNull().forEachIndexed { i, dir ->
            val p = dir.absolutePath
            val idx = p.indexOf("/Android/data")
            if (idx > 0) {
                val root = p.substring(0, idx)
                result += rootFor(if (i == 0) "SD card" else "External storage ${i + 1}", root, removable = true)
            }
        }
        return result
    }

    private fun rootFor(name: String, path: String, removable: Boolean): StorageRoot {
        return try {
            val st = StatFs(path)
            StorageRoot(name, path, st.totalBytes, st.availableBytes, removable)
        } catch (e: Exception) {
            StorageRoot(name, path, 0, 0, removable)
        }
    }

    fun list(dir: File, showHidden: Boolean): List<FileItem> {
        val children = dir.listFiles() ?: return emptyList()
        return children
            .filter { showHidden || !it.name.startsWith(".") }
            .map { it.toItem() }
    }

    /** Builds the MediaStore query for a category. Returns selection + args. */
    private fun selectionFor(cat: Category, showHidden: Boolean, newSince: Long): Pair<String, Array<String>>? {
        val data = MediaStore.Files.FileColumns.DATA
        val type = MediaStore.Files.FileColumns.MEDIA_TYPE
        val hidden = if (showHidden) "" else " AND $data NOT LIKE '%/.%'"
        fun byExt(exts: Collection<String>): Pair<String, Array<String>> {
            val sel = exts.joinToString(" OR ", prefix = "(", postfix = ")") { "$data LIKE ?" }
            return (sel + hidden) to exts.map { "%.$it" }.toTypedArray()
        }
        return when (cat) {
            Category.IMAGES -> "$type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}$hidden" to emptyArray()
            Category.AUDIO -> "$type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO}$hidden" to emptyArray()
            Category.VIDEOS -> "$type = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}$hidden" to emptyArray()
            Category.DOCUMENTS -> byExt(DOCUMENT_CATEGORY_EXT)
            Category.ARCHIVES -> byExt(ARCHIVE_EXT)
            Category.APKS -> byExt(listOf("apk"))
            Category.RECENT ->
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} > ? AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL$hidden" to
                    arrayOf((newSince / 1000).toString())
            Category.DOWNLOADS -> null
        }
    }

    fun stat(ctx: Context, cat: Category, showHidden: Boolean, newSince: Long): CategoryStat {
        if (cat == Category.DOWNLOADS) {
            var n = 0; var size = 0L
            File(downloadsPath).walkTopDown()
                .onEnter { showHidden || !it.name.startsWith(".") }
                .filter { it.isFile && (showHidden || !it.name.startsWith(".")) }
                .forEach { n++; size += it.length() }
            return CategoryStat(n, size)
        }
        val (sel, args) = selectionFor(cat, showHidden, newSince) ?: return CategoryStat(0, 0)
        var n = 0; var size = 0L
        try {
            ctx.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.Files.FileColumns.SIZE), sel, args, null
            )?.use { c ->
                while (c.moveToNext()) { n++; size += c.getLong(0) }
            }
        } catch (e: Exception) { }
        return CategoryStat(n, size)
    }

    fun category(ctx: Context, cat: Category, showHidden: Boolean, newSince: Long): List<FileItem> {
        if (cat == Category.DOWNLOADS) return list(File(downloadsPath), showHidden)
        val (sel, args) = selectionFor(cat, showHidden, newSince) ?: return emptyList()
        val out = ArrayList<FileItem>()
        val limit = if (cat == Category.RECENT) 1000 else Int.MAX_VALUE
        try {
            ctx.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(MediaStore.Files.FileColumns.DATA),
                sel, args,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            )?.use { c ->
                val col = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                while (c.moveToNext() && out.size < limit) {
                    val path = c.getString(col) ?: continue
                    val f = File(path)
                    if (f.isFile) out += f.toItem(countChildren = false)
                }
            }
        } catch (e: Exception) { /* ignore and return what we have */ }
        return out
    }

    /** Groups category files by the folder they are in, biggest album first. */
    fun groupByFolder(items: List<FileItem>): List<FolderGroup> =
        items.groupBy { it.path.substringBeforeLast('/') }
            .map { (dir, files) ->
                val newest = files.maxBy { it.modified }
                FolderGroup(
                    path = dir,
                    name = dir.substringAfterLast('/'),
                    count = files.size,
                    size = files.sumOf { it.size },
                    latest = newest.modified,
                    cover = newest.path,
                )
            }

    /** Total size and file/folder counts of a folder, for Properties. */
    suspend fun folderInfo(dir: File): Triple<Long, Int, Int> {
        var size = 0L; var files = 0; var folders = 0; var n = 0
        for (f in dir.walkTopDown()) {
            if (++n % 300 == 0) currentCoroutineContext().ensureActive()
            if (f == dir) continue
            if (f.isDirectory) folders++ else { files++; size += f.length() }
        }
        return Triple(size, files, folders)
    }

    suspend fun search(root: File, query: String, showHidden: Boolean): List<FileItem> {
        val out = ArrayList<FileItem>()
        var n = 0
        for (f in root.walkTopDown().onEnter { it == root || showHidden || !it.name.startsWith(".") }) {
            if (++n % 200 == 0) currentCoroutineContext().ensureActive()
            if (f == root) continue
            if (!showHidden && f.name.startsWith(".")) continue
            if (f.name.contains(query, ignoreCase = true)) {
                out += f.toItem()
                if (out.size >= 1000) break
            }
        }
        return out
    }
}
