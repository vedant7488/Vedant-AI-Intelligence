package com.vedant.aiintelligence

import android.content.Context
import android.os.Build
import android.os.StatFs
import android.content.ComponentCallbacks2
import java.io.File

/**
 * Central resource policy shared by the activity and capture service.
 * It only removes disposable cache files; journals, preferences, histories and backups are never deleted.
 */
object ResourceBudgetManager {
    const val MIN_HEAP_FOR_CAPTURE_BYTES: Long = 32L * 1024L * 1024L
    const val MIN_FREE_STORAGE_BYTES: Long = 128L * 1024L * 1024L

    data class Snapshot(
        val availableHeapBytes: Long,
        val freeStorageBytes: Long
    )

    fun blockReason(availableHeapBytes: Long, freeStorageBytes: Long): String? = when {
        availableHeapBytes < MIN_HEAP_FOR_CAPTURE_BYTES ->
            "Low app memory. Close unused apps and retry screen capture."
        freeStorageBytes < MIN_FREE_STORAGE_BYTES ->
            "Low device storage. Free at least 128 MB and retry screen capture."
        else -> null
    }

    fun snapshot(context: Context): Snapshot {
        val runtime = Runtime.getRuntime()
        val availableHeap = (runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory()))
            .coerceAtLeast(0L)
        val storage = StatFs(context.filesDir.absolutePath).availableBytes
        return Snapshot(availableHeap, storage)
    }

    fun captureBlockReason(context: Context): String? {
        val current = snapshot(context)
        return blockReason(current.availableHeapBytes, current.freeStorageBytes)
    }

    fun onTrimMemory(context: Context, level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            clearTemporaryCache(context)
        }
    }

    fun clearTemporaryCache(context: Context): Long {
        var reclaimed = 0L
        val roots = listOfNotNull(context.cacheDir, context.externalCacheDir)
        roots.forEach { root ->
            root.listFiles()?.forEach { child ->
                reclaimed += deleteTree(child)
            }
        }
        return reclaimed
    }

    private fun deleteTree(file: File): Long {
        if (!file.exists()) return 0L
        val bytes = if (file.isFile) file.length() else {
            file.listFiles()?.sumOf { deleteTree(it) } ?: 0L
        }
        if (file.isDirectory) file.deleteRecursively() else file.delete()
        return bytes
    }
}
