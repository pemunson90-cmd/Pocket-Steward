package com.pocketsteward.app.browser

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Builds and unpacks zips in the app's private scratch space.
 *
 * Nothing here writes to the person's storage. A finished zip, or the files
 * unpacked from one, sit in a scratch folder under the app's own cache until
 * the Files tab turns them into an ordinary plan of copy steps: confirmation
 * sheet, journal, Undo. The scratch folder holds only copies this class made,
 * so clearing it never removes anything of the person's.
 */
object ZipWork {

    private const val STAGING = "browser-staging"
    private const val STALE_MS = 24L * 60 * 60 * 1000

    /** Files one zip may hold; a guard against packing a whole drive by accident. */
    const val MAX_ZIP_FILES = 20_000

    data class Zipped(val file: File, val files: Int, val skipped: List<String>)

    data class Unzipped(val folder: File, val files: Int, val bytes: Long, val skipped: List<String>)

    fun newStagingDir(context: Context): File {
        val dir = File(File(context.cacheDir, STAGING), System.currentTimeMillis().toString() + "-" + System.nanoTime().toString(36))
        if (!dir.mkdirs() && !dir.isDirectory) throw IOException("Couldn't prepare scratch space for this.")
        return dir
    }

    /** Removes one scratch folder. Refuses anything that isn't inside the scratch area. */
    fun clear(dir: File?) {
        if (dir == null) return
        val parent = dir.parentFile ?: return
        if (parent.name != STAGING) return
        runCatching { dir.deleteRecursively() }
    }

    /** Scratch folders left by a run that was interrupted more than a day ago. */
    fun sweepStale(context: Context) {
        runCatching {
            val now = System.currentTimeMillis()
            File(context.cacheDir, STAGING).listFiles()?.forEach { dir ->
                if (now - dir.lastModified() > STALE_MS) dir.deleteRecursively()
            }
        }
    }

    /**
     * Packs [sources] (files and whole folders) into [target]. Folder
     * structure is kept; empty folders are kept too.
     */
    suspend fun zip(sources: List<File>, target: File, onProgress: (Int) -> Unit): Zipped {
        val needed = sources.sumOf { sizeOf(it, MAX_ZIP_FILES) }
        val free = target.parentFile?.usableSpace ?: 0L
        // Worst case a zip is as large as what goes in, and it is then copied into place.
        if (needed > free) throw IOException("Not enough free space to build this zip.")

        val skipped = mutableListOf<String>()
        val usedTop = HashSet<String>()
        var files = 0
        try {
            ZipOutputStream(target.outputStream().buffered(64 * 1024)).use { out ->
                suspend fun add(file: File, entryName: String) {
                    currentCoroutineContext().ensureActive()
                    if (file.isDirectory) {
                        val children = file.listFiles()
                        if (children == null) {
                            skipped += "${file.name} couldn't be read and was left out."
                            return
                        }
                        if (children.isEmpty()) {
                            out.putNextEntry(ZipEntry("$entryName/").apply { time = file.lastModified() })
                            out.closeEntry()
                        }
                        for (child in children.sortedBy { it.name.lowercase() }) add(child, "$entryName/${child.name}")
                    } else {
                        if (files >= MAX_ZIP_FILES) throw IOException("That's more than ${"%,d".format(MAX_ZIP_FILES)} files, past the limit for one zip. Zip it in smaller parts.")
                        out.putNextEntry(ZipEntry(entryName).apply { time = file.lastModified() })
                        file.inputStream().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                out.write(buffer, 0, n)
                            }
                        }
                        out.closeEntry()
                        files++
                        if (files % 25 == 0) onProgress(files)
                    }
                }
                for (source in sources) {
                    if (!source.exists()) {
                        skipped += "${source.name} is no longer there and was left out."
                        continue
                    }
                    // Two picks with the same name (from a search, say) get "(2)" inside the zip.
                    val top = BrowserLogic.uniqueName(source.name, usedTop)
                    usedTop += top
                    add(source, top)
                }
            }
        } catch (t: Throwable) {
            runCatching { target.delete() }
            throw t
        }
        if (files == 0 && target.length() <= 22L) {
            runCatching { target.delete() }
            throw IOException("There was nothing to zip.")
        }
        return Zipped(target, files, skipped)
    }

    /**
     * Unpacks [zip] into [into] (which must not exist yet). Entries that try
     * to climb out of the folder, and names storage can't hold, are left out
     * and listed. Stops outright past [maxFiles] or when scratch space runs
     * short, leaving nothing half done.
     */
    suspend fun unzip(zip: File, into: File, maxFiles: Int, onProgress: (Int) -> Unit): Unzipped {
        if (!into.mkdirs()) throw IOException("Couldn't prepare scratch space for this.")
        val skipped = mutableListOf<String>()
        var files = 0
        var bytes = 0L
        // Unpacked files sit in scratch space and are then copied into place, so both must fit.
        val budget = (into.usableSpace / 2) - (64L * 1024 * 1024)
        try {
            ZipFile(zip).use { archive ->
                val entries = archive.entries().toList()
                val fileEntries = entries.count { !it.isDirectory }
                if (fileEntries > maxFiles) {
                    throw IOException("This zip holds ${"%,d".format(fileEntries)} files, past the ${"%,d".format(maxFiles)} limit for one unpack.")
                }
                val declared = entries.sumOf { it.size.coerceAtLeast(0L) }
                if (declared > budget) throw IOException("Not enough free space to unpack this zip.")
                val takenByDir = HashMap<String, HashSet<String>>()
                for (entry in entries) {
                    currentCoroutineContext().ensureActive()
                    val segments = safeSegments(entry.name)
                    if (segments == null) {
                        skipped += "Left out “${entry.name.take(80)}”: its path isn't safe to unpack."
                        continue
                    }
                    if (segments.isEmpty()) continue
                    val out = segments.fold(into) { dir, seg -> File(dir, seg) }
                    if (entry.isDirectory) {
                        out.mkdirs()
                        continue
                    }
                    val parent = out.parentFile ?: continue
                    parent.mkdirs()
                    // Shared storage ignores case, so "a.txt" and "A.TXT" can't both land.
                    val siblings = takenByDir.getOrPut(parent.absolutePath) { HashSet() }
                    if (!siblings.add(out.name.lowercase()) || out.exists()) {
                        skipped += "Left out a second “${segments.joinToString("/")}”: the zip has two files with that name."
                        continue
                    }
                    archive.getInputStream(entry).use { input ->
                        out.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                bytes += n
                                // Counted as written, not as the zip claims, so a
                                // zip that lies about its size still stops here.
                                if (bytes > budget) throw IOException("Not enough free space to unpack this zip.")
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                    if (entry.time > 0) runCatching { out.setLastModified(entry.time) }
                    files++
                    if (files % 25 == 0) onProgress(files)
                }
            }
        } catch (encrypted: ZipException) {
            runCatching { into.deleteRecursively() }
            val text = encrypted.message.orEmpty().lowercase()
            throw IOException(
                if ("encrypt" in text) "This zip is password protected, which Pocket Steward can't open."
                else "This zip couldn't be read; it may be damaged or a kind Pocket Steward can't open.",
            )
        } catch (t: Throwable) {
            runCatching { into.deleteRecursively() }
            throw t
        }
        if (files == 0) {
            runCatching { into.deleteRecursively() }
            throw IOException("This zip has no files in it.")
        }
        return Unzipped(into, files, bytes, skipped.take(20) + if (skipped.size > 20) listOf("…and ${skipped.size - 20} more left out.") else emptyList())
    }

    /**
     * The entry's path as plain folder and file names, or null when it is
     * absolute, climbs upward, or holds a name storage would refuse.
     */
    internal fun safeSegments(entryName: String): List<String>? {
        val normal = entryName.replace('\\', '/')
        if (normal.startsWith("/") || (normal.length > 1 && normal[1] == ':')) return null
        val segments = normal.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.any { it == ".." }) return null
        if (segments.any { BrowserLogic.validName(it) != null || it.trim() != it }) return null
        return segments
    }

    private fun sizeOf(file: File, maxFiles: Int): Long {
        var total = 0L
        var seen = 0
        val stack = ArrayDeque<File>()
        stack.addLast(file)
        while (stack.isNotEmpty() && seen <= maxFiles) {
            val f = stack.removeLast()
            if (f.isDirectory) f.listFiles()?.forEach { stack.addLast(it) } else {
                total += f.length()
                seen++
            }
        }
        return total
    }
}
