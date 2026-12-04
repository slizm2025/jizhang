package com.example.jizhang.data.backup

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SnapshotItem(
    val fileName: String,
    val lastModified: Long,
    val sizeBytes: Long,
    val file: File
)

object BackupSnapshots {
    private const val SNAPSHOT_DIR_NAME = "snapshots"
    private const val PREFIX = "snapshot-"
    private const val SUFFIX = ".json"
    private const val TMP_SUFFIX = ".tmp"
    private const val MAX_SNAPSHOTS = 3
    private val publishLock = Any()

    fun getSnapshotDir(context: Context): File {
        return File(context.filesDir, SNAPSHOT_DIR_NAME)
    }

    suspend fun listSnapshots(context: Context): List<SnapshotItem> = withContext(Dispatchers.IO) {
        val dir = getSnapshotDir(context)
        if (!dir.exists() || !dir.isDirectory) {
            return@withContext emptyList()
        }
        val canonicalDir = dir.canonicalFile
        dir.listFiles { file ->
            file.isFile && file.name.startsWith(PREFIX) && file.name.endsWith(SUFFIX)
        }?.filter { file ->
            file.canonicalFile.parentFile == canonicalDir
        }?.map { file ->
            SnapshotItem(
                fileName = file.name,
                lastModified = file.lastModified(),
                sizeBytes = file.length(),
                file = file
            )
        }?.sortedWith(
            compareByDescending<SnapshotItem> { it.lastModified }
                .thenByDescending { it.fileName }
        ) ?: emptyList()
    }

    suspend fun saveSnapshot(context: Context, jsonContent: String): File =
        withContext(Dispatchers.IO) {
            val dir = getSnapshotDir(context)
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val canonicalDir = dir.canonicalFile

            val timePrefix = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val tempFile = File.createTempFile(".tmp-$PREFIX$timePrefix-", TMP_SUFFIX, dir)
            val canonicalTempFile = tempFile.canonicalFile
            if (canonicalTempFile.parentFile != canonicalDir) {
                tempFile.delete()
                throw SecurityException("快照文件路径不合法")
            }

            try {
                FileOutputStream(tempFile).use { fos ->
                    fos.write(jsonContent.toByteArray(Charsets.UTF_8))
                    fos.flush()
                    fos.fd.sync()
                }

                currentCoroutineContext().ensureActive()
                synchronized(publishLock) {
                    var candidate: File
                    var counter = 0
                    do {
                        val name = if (counter == 0) {
                            "$PREFIX$timePrefix$SUFFIX"
                        } else {
                            "$PREFIX$timePrefix-$counter$SUFFIX"
                        }
                        candidate = File(dir, name)
                        counter++
                    } while (candidate.exists())

                    if (!tempFile.renameTo(candidate)) {
                        throw IOException("重命名临时快照文件失败")
                    }
                    candidate
                }
            } catch (e: CancellationException) {
                tempFile.delete()
                throw e
            } catch (e: Throwable) {
                tempFile.delete()
                throw e
            }
        }

    suspend fun readSnapshot(context: Context, file: File): String = withContext(Dispatchers.IO) {
        val dir = getSnapshotDir(context)
        val canonicalDir = dir.canonicalFile
        val canonicalFile = file.canonicalFile

        if (canonicalFile.parentFile != canonicalDir ||
            !canonicalFile.name.startsWith(PREFIX) ||
            !canonicalFile.name.endsWith(SUFFIX) ||
            !canonicalFile.isFile
        ) {
            throw SecurityException("快照文件不存在或不在安全快照目录中: ${file.name}")
        }

        canonicalFile.readText()
    }

    suspend fun pruneSnapshots(context: Context, protectedFile: File): Unit =
        withContext(Dispatchers.IO) {
            val dir = getSnapshotDir(context)
            val canonicalDir = dir.canonicalFile
            val canonicalProtected = protectedFile.canonicalFile

            if (canonicalProtected.parentFile != canonicalDir ||
                !canonicalProtected.name.startsWith(PREFIX) ||
                !canonicalProtected.name.endsWith(SUFFIX) ||
                !canonicalProtected.exists() ||
                !canonicalProtected.isFile
            ) {
                throw SecurityException("受保护快照文件不存在或不在安全快照目录中: ${protectedFile.name}")
            }

            val files = dir.listFiles { f ->
                f.isFile && f.name.startsWith(PREFIX) && f.name.endsWith(SUFFIX)
            } ?: throw IOException("无法列出快照目录")

            // 清理因进程异常终止遗留的孤立临时快照文件（超过 5 分钟未重命名的 .tmp-snapshot-*.tmp）
            val orphanCutoffMs = System.currentTimeMillis() - 5 * 60 * 1000L
            dir.listFiles { f ->
                f.isFile && f.name.startsWith(".tmp-snapshot-") && f.name.endsWith(".tmp")
            }?.forEach { tmpFile ->
                if (tmpFile.canonicalFile.parentFile == canonicalDir && tmpFile.lastModified() < orphanCutoffMs) {
                    tmpFile.delete()
                }
            }

            // 即使系统时间回拨，也必须保留受保护的快照文件
            val olderFiles = files.filter {
                it.canonicalFile.parentFile == canonicalDir && it.canonicalFile != canonicalProtected
            }.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })

            val failedNames = mutableListOf<String>()
            olderFiles.drop(MAX_SNAPSHOTS - 1).forEach { oldFile ->
                if (oldFile.canonicalFile.parentFile == canonicalDir) {
                    if (!oldFile.delete()) {
                        failedNames.add(oldFile.name)
                    }
                }
            }
            if (failedNames.isNotEmpty()) {
                throw IOException("删除旧快照失败: ${failedNames.joinToString(", ")}")
            }
        }

    suspend fun deleteSnapshot(context: Context, file: File): Unit = withContext(Dispatchers.IO) {
        val dir = getSnapshotDir(context)
        val canonicalDir = dir.canonicalFile
        val canonicalFile = file.canonicalFile

        if (canonicalFile.parentFile != canonicalDir ||
            !canonicalFile.name.startsWith(PREFIX) ||
            !canonicalFile.name.endsWith(SUFFIX) ||
            !canonicalFile.exists() ||
            !canonicalFile.isFile
        ) {
            throw SecurityException("待删除快照文件不存在或不在安全快照目录中: ${file.name}")
        }

        if (!canonicalFile.delete()) {
            throw IOException("删除快照文件失败: ${file.name}")
        }
    }
}
