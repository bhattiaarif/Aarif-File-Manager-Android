package com.aarifapps.filemanager

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

fun mimeOf(name: String): String {
    val ext = extOf(name)
    return when (ext) {
        "epub" -> "application/epub+zip"
        "mobi" -> "application/x-mobipocket-ebook"
        "fb2" -> "application/x-fictionbook+xml"
        "md", "log", "ini", "kt", "java", "py", "srt" -> "text/plain"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }
}

fun uriFor(ctx: Context, file: File): Uri =
    FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)

private fun viewIntent(ctx: Context, file: File): Intent =
    Intent(Intent.ACTION_VIEW)
        .setDataAndType(uriFor(ctx, file), mimeOf(file.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

/** Opens with the default app, or Android's "Open with ... Just once / Always" list. */
fun openFile(ctx: Context, file: File) {
    try {
        ctx.startActivity(viewIntent(ctx, file).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "No app can open this file", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(ctx, "Can't open: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

/** Always asks which app to use, even if a default is set. */
fun openWith(ctx: Context, file: File) {
    try {
        ctx.startActivity(Intent.createChooser(viewIntent(ctx, file), "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, "No app can open this file", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(ctx, "Can't open: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

fun shareFiles(ctx: Context, files: List<File>) {
    val list = files.filter { it.isFile }
    if (list.isEmpty()) {
        Toast.makeText(ctx, "Folders can't be shared, only files", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val uris = ArrayList(list.map { uriFor(ctx, it) })
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).setType(mimeOf(list[0].name)).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(intent, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(ctx, "Can't share: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

/** Opens the system "All files access" switch for this app (Android 11+). */
fun allFilesAccessIntent(ctx: Context): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    return Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${ctx.packageName}")
    )
}

fun allFilesAccessFallbackIntent(): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    return Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
}
