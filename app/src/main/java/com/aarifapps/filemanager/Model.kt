package com.aarifapps.filemanager

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FileItem(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val modified: Long,
    val childCount: Int = -1,
) {
    val file: File get() = File(path)
    val kind: Kind get() = kindOf(name, isDir)
}

fun File.toItem(countChildren: Boolean = true): FileItem {
    val dir = isDirectory
    return FileItem(
        path = absolutePath,
        name = name,
        isDir = dir,
        size = if (dir) 0L else length(),
        modified = lastModified(),
        childCount = if (dir && countChildren) (list()?.size ?: 0) else -1,
    )
}

enum class Category(val label: String) {
    IMAGES("Images"),
    AUDIO("Audio"),
    VIDEOS("Videos"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives"),
    APKS("APKs"),
    DOWNLOADS("Downloads"),
    RECENT("New files"),
}

/** Size and number of files in a category, shown under its home tile. */
data class CategoryStat(val count: Int, val size: Long)

/** A folder that holds files of one category (an "album"). */
data class FolderGroup(
    val path: String,
    val name: String,
    val count: Int,
    val size: Long,
    val latest: Long,
    val cover: String,
)

enum class ViewMode { LIST, GRID }

data class ViewOpts(val mode: ViewMode, val sortBy: SortBy, val ascending: Boolean)

enum class SortBy(val label: String) { NAME("Name"), DATE("Date modified"), SIZE("Size"), TYPE("Type") }

data class StorageRoot(
    val name: String,
    val path: String,
    val total: Long,
    val free: Long,
    val removable: Boolean,
)

sealed interface Screen {
    data object Home : Screen
    data class Folder(val path: String) : Screen
    data class CategoryList(val category: Category) : Screen
    /** Files of one category inside one folder (e.g. Images > WhatsApp Images). */
    data class Album(val category: Category, val folder: String) : Screen
}

data class Clip(val paths: List<String>, val cut: Boolean)

data class OpProgress(val title: String, val done: Long, val total: Long, val current: String)

enum class Kind { FOLDER, IMAGE, AUDIO, VIDEO, PDF, DOC, SHEET, SLIDES, TEXT, EBOOK, ARCHIVE, APK, OTHER }

val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "ico")
val AUDIO_EXT = setOf("mp3", "wav", "flac", "aac", "m4a", "ogg", "opus", "wma", "amr", "mid", "midi")
val VIDEO_EXT = setOf("mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "wmv", "m4v", "ts")
val DOC_EXT = setOf("doc", "docx", "odt", "rtf")
val SHEET_EXT = setOf("xls", "xlsx", "ods", "csv")
val SLIDES_EXT = setOf("ppt", "pptx", "odp")
val TEXT_EXT = setOf("txt", "md", "log", "json", "xml", "html", "htm", "css", "js", "kt", "java", "py", "ini", "srt")
val EBOOK_EXT = setOf("epub", "mobi", "azw3", "fb2", "djvu")
val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
val DOCUMENT_CATEGORY_EXT = setOf("pdf") + DOC_EXT + SHEET_EXT + SLIDES_EXT + EBOOK_EXT + setOf("txt", "md", "html", "htm")

fun extOf(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

fun kindOf(name: String, isDir: Boolean): Kind {
    if (isDir) return Kind.FOLDER
    return when (val e = extOf(name)) {
        in IMAGE_EXT -> Kind.IMAGE
        in AUDIO_EXT -> Kind.AUDIO
        in VIDEO_EXT -> Kind.VIDEO
        "pdf" -> Kind.PDF
        in DOC_EXT -> Kind.DOC
        in SHEET_EXT -> Kind.SHEET
        in SLIDES_EXT -> Kind.SLIDES
        in TEXT_EXT -> Kind.TEXT
        in EBOOK_EXT -> Kind.EBOOK
        in ARCHIVE_EXT -> Kind.ARCHIVE
        "apk" -> Kind.APK
        else -> if (e.isEmpty()) Kind.OTHER else Kind.OTHER
    }
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var v = bytes / 1024.0
    var i = 0
    while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
    return if (v >= 100) String.format(Locale.US, "%.0f %s", v, units[i])
    else String.format(Locale.US, "%.1f %s", v, units[i])
}

private val dateFmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
private val dateTimeFmt = SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.US)
fun formatDate(ms: Long): String = synchronized(dateFmt) { dateFmt.format(Date(ms)) }
fun formatDateTime(ms: Long): String = synchronized(dateTimeFmt) { dateTimeFmt.format(Date(ms)) }
