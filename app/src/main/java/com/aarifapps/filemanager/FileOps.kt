package com.aarifapps.filemanager

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

typealias Reporter = (done: Long, total: Long, current: String) -> Unit

class OpResult(val errors: List<String>, val touched: List<String>)

object FileOps {

    /** "name.ext" -> "name (1).ext" until the name is free. */
    fun uniqueTarget(dir: File, name: String): File {
        var target = File(dir, name)
        if (!target.exists()) return target
        val dot = name.lastIndexOf('.')
        val hasExt = dot > 0
        val base = if (hasExt) name.substring(0, dot) else name
        val ext = if (hasExt) name.substring(dot) else ""
        var i = 1
        while (target.exists()) {
            target = File(dir, "$base ($i)$ext")
            i++
        }
        return target
    }

    private fun sizeOf(f: File): Long =
        if (f.isDirectory) f.walkTopDown().filter { it.isFile }.sumOf { it.length() } else f.length()

    private fun countOf(f: File): Long =
        if (f.isDirectory) f.walkTopDown().count().toLong() else 1L

    private class Throttle(val report: Reporter) {
        private var last = 0L
        fun send(done: Long, total: Long, current: String, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (force || now - last > 120) { last = now; report(done, total, current) }
        }
    }

    suspend fun transfer(sources: List<File>, destDir: File, move: Boolean, report: Reporter): OpResult {
        val errors = mutableListOf<String>()
        val touched = mutableListOf<String>()
        val t = Throttle(report)
        val destCanon = destDir.canonicalPath

        // Fast path for moves on the same storage: a rename needs no copying.
        val toCopy = mutableListOf<File>()
        for (src in sources) {
            if (!src.exists()) { errors += "${src.name} no longer exists"; continue }
            val srcCanon = src.canonicalPath
            if (src.isDirectory && (destCanon == srcCanon || destCanon.startsWith("$srcCanon/"))) {
                errors += "Can't put \"${src.name}\" inside itself"; continue
            }
            if (move) {
                if (src.parentFile?.canonicalPath == destCanon) continue // already here
                val target = uniqueTarget(destDir, src.name)
                if (src.renameTo(target)) {
                    touched += src.absolutePath; touched += target.absolutePath
                    continue
                }
            }
            toCopy += src
        }
        if (toCopy.isEmpty()) return OpResult(errors, touched)

        val total = toCopy.sumOf { sizeOf(it) }
        var done = 0L
        val buf = ByteArray(256 * 1024)

        suspend fun copyFile(src: File, dst: File) {
            t.send(done, total, src.name)
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        t.send(done, total, src.name)
                    }
                }
            }
            dst.setLastModified(src.lastModified())
            touched += dst.absolutePath
        }

        suspend fun copyAny(src: File, dst: File) {
            if (src.isDirectory) {
                if (!dst.exists() && !dst.mkdirs()) throw Exception("Can't create folder ${dst.name}")
                src.listFiles()?.forEach { child -> copyAny(child, File(dst, child.name)) }
            } else {
                copyFile(src, dst)
            }
        }

        for (src in toCopy) {
            val target = uniqueTarget(destDir, src.name)
            try {
                copyAny(src, target)
                if (move) {
                    if (src.deleteRecursively()) touched += src.absolutePath
                    else errors += "Copied but couldn't remove ${src.name}"
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                target.deleteRecursively() // remove the half-copied item
                throw e
            } catch (e: Exception) {
                errors += "${src.name}: ${e.message ?: "failed"}"
            }
        }
        t.send(total, total, "", force = true)
        return OpResult(errors, touched)
    }

    suspend fun delete(sources: List<File>, report: Reporter): OpResult {
        val errors = mutableListOf<String>()
        val touched = mutableListOf<String>()
        val t = Throttle(report)
        val total = sources.sumOf { countOf(it) }
        var done = 0L
        for (src in sources) {
            // Delete children first (bottom-up) so progress moves smoothly.
            for (f in src.walkBottomUp()) {
                currentCoroutineContext().ensureActive()
                if (!f.delete() && f.exists()) errors += "Couldn't delete ${f.name}"
                else touched += f.absolutePath
                done++
                t.send(done, total, f.name)
            }
        }
        t.send(total, total, "", force = true)
        return OpResult(errors.distinct().take(20), touched)
    }
}
