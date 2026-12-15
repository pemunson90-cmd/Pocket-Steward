package com.pocketsteward.app.storage

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager

/**
 * The storage volumes the phone has mounted right now: internal storage plus
 * any SD card or USB drive. Direct mode can read and change all of them under
 * all-files access.
 *
 * Every volume is its own safety boundary. Protection checks, the mirrored
 * Trash and scope matching are all anchored to the root of the volume a path
 * sits on, so a file trashed on a USB drive lands in that drive's own
 * `PocketSteward/Trash` (a plain rename, never a cross-drive copy) and a
 * do-not-sort marker anywhere above a file is honoured on every drive.
 */
object DirectVolumes {

    data class Volume(
        /** Absolute path of the volume's top folder, no trailing slash. */
        val root: String,
        /** What Android calls it, such as "SD card" or the drive's own name. */
        val label: String,
        val primary: Boolean,
        val readOnly: Boolean,
    )

    @Suppress("DEPRECATION")
    fun primaryRoot(): String = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')

    /** Mounted volumes, internal storage first. Never throws; a failed lookup yields internal storage only. */
    fun mounted(context: Context): List<Volume> {
        val primary = primaryRoot()
        val found = runCatching {
            val manager = context.getSystemService(StorageManager::class.java)
            manager.storageVolumes.mapNotNull { volume ->
                val state = volume.state
                if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) return@mapNotNull null
                val dir = volume.directory?.absolutePath?.trimEnd('/') ?: return@mapNotNull null
                if (dir.isBlank()) return@mapNotNull null
                Volume(
                    root = dir,
                    label = if (volume.isPrimary || dir == primary) "Internal storage" else (volume.getDescription(context)?.takeIf { it.isNotBlank() } ?: "Drive"),
                    primary = volume.isPrimary || dir == primary,
                    readOnly = state == Environment.MEDIA_MOUNTED_READ_ONLY,
                )
            }
        }.getOrDefault(emptyList())
        val others = found.filter { !it.primary && it.root != primary }.distinctBy { it.root }
        return listOf(Volume(primary, "Internal storage", primary = true, readOnly = false)) + others
    }

    /**
     * Root of the mounted volume that holds [path]. A path on no known volume
     * answers internal storage, which makes every protection check on it fail
     * closed ("must be below the storage root") exactly as before.
     */
    fun rootFor(context: Context, path: String): String {
        val primary = primaryRoot()
        if (path == primary || path.startsWith("$primary/")) return primary
        return mounted(context).firstOrNull { !it.primary && (path == it.root || path.startsWith(it.root + "/")) }?.root ?: primary
    }
}
