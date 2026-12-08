package me.rerere.awara.data.download

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

private val SAF_CHILDREN_PROJECTION =
    arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )

/** 递归扫描子文件夹时的最大向下遍历深度，防止深层嵌套或虚拟目录导致扫描卡顿。 */
internal const val DEFAULT_MAX_SCAN_SUBFOLDER_DEPTH = 5

/**
 * 下载目录文件枚举协作者。
 *
 * 隔离 SAF 游标投影批量查询与 Android 8-9 公共目录遍历逻辑，支持单层枚举与带深度上限的可选子目录递归扫描。
 */
internal object DownloadDirectoryEnumerator {
    /**
     * 通过 `DocumentsContract` 游标投影查询 SAF 目录树中的普通文件。
     *
     * 当 [includeSubfolders] 为 true 时，以广度优先方式向下递归遍历至多 [maxDepth] 层子目录，
     * 自动跳过隐藏目录（以 `.` 开头）、受限系统目录以及已访问过的文档节点。
     *
     * @param context 应用上下文
     * @param treeUri 已获读取权限的 SAF Tree URI
     * @param isRestricted 判断 URI 是否指向受限系统目录的拦截器
     * @param includeSubfolders 是否递归扫描子文件夹
     * @param maxDepth 允许向下递归的最大层级数
     * @return 发现的普通文件候选列表
     */
    fun listSafTreeFiles(
        context: Context,
        treeUri: Uri,
        isRestricted: (Uri) -> Boolean,
        includeSubfolders: Boolean = false,
        maxDepth: Int = DEFAULT_MAX_SCAN_SUBFOLDER_DEPTH,
    ): List<ScannedFileCandidate> {
        if (isRestricted(treeUri)) return emptyList()
        val rootDocumentId =
            runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                ?: return emptyList()

        val results = mutableListOf<ScannedFileCandidate>()
        val queue = ArrayDeque<Pair<String, Int>>()
        val visitedDirs = HashSet<String>()
        queue.addLast(rootDocumentId to 0)
        visitedDirs += rootDocumentId

        while (queue.isNotEmpty()) {
            val (currentDocId, depth) = queue.removeFirst()
            val childrenUri =
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
            runCatching {
                context.contentResolver
                    .query(childrenUri, SAF_CHILDREN_PROJECTION, null, null, null)
                    ?.use { cursor ->
                        val columns = SafDocumentColumns.from(cursor)
                        while (cursor.moveToNext()) {
                            when (val entry = readEntry(cursor, treeUri, columns)) {
                                is SafChildEntry.File -> results += entry.candidate
                                is SafChildEntry.Directory -> {
                                    if (
                                        includeSubfolders &&
                                            depth < maxDepth &&
                                            !entry.displayName.startsWith(".") &&
                                            !isRestricted(entry.documentUri) &&
                                            visitedDirs.add(entry.documentId)
                                    ) {
                                        queue.addLast(entry.documentId to (depth + 1))
                                    }
                                }
                                null -> Unit
                            }
                        }
                    }
            }
        }
        return results
    }

    /**
     * 在 Android 8.0-9（API 26-28）公共 `Download/<folderName>` 目录枚举已存在的普通文件。
     *
     * @param context 应用上下文
     * @param folderName 公共下载目录下的子目录名称
     * @param includeSubfolders 是否递归扫描子文件夹
     * @param maxDepth 允许向下递归的最大层级数
     * @return 通过 `FileProvider` 暴露 URI 的文件候选列表
     */
    fun listLegacyPublicFiles(
        context: Context,
        folderName: String,
        includeSubfolders: Boolean = false,
        maxDepth: Int = DEFAULT_MAX_SCAN_SUBFOLDER_DEPTH,
    ): List<ScannedFileCandidate> {
        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        @Suppress("DEPRECATION")
        val publicDownloads =
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                ?: return emptyList()
        val rootDir = File(publicDownloads, folderName)
        return collectLegacyDirectoryFiles(
            rootDir = rootDir,
            includeSubfolders = includeSubfolders,
            maxDepth = maxDepth,
            uriForFile = { file ->
                runCatching {
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.provider",
                            file,
                        ).toString()
                    }
                    .getOrNull()
            },
        )
    }

    /** 纯文件系统目录遍历辅助函数（支持有界递归、隐藏/受限目录跳过与符号链接防环，便于 JVM 单测直接覆盖）。 */
    internal fun collectLegacyDirectoryFiles(
        rootDir: File,
        includeSubfolders: Boolean,
        maxDepth: Int = DEFAULT_MAX_SCAN_SUBFOLDER_DEPTH,
        uriForFile: (File) -> String?,
    ): List<ScannedFileCandidate> {
        if (!rootDir.isDirectory) return emptyList()
        val results = mutableListOf<ScannedFileCandidate>()
        val queue = ArrayDeque<Pair<File, Int>>()
        val visitedPaths = HashSet<String>()
        val rootCanonical = runCatching { rootDir.canonicalPath }.getOrElse { rootDir.absolutePath }
        queue.addLast(rootDir to 0)
        visitedPaths += rootCanonical

        while (queue.isNotEmpty()) {
            val (dir, depth) = queue.removeFirst()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    if (
                        includeSubfolders &&
                            depth < maxDepth &&
                            !child.name.startsWith(".") &&
                            !isRestrictedAndroidPath(child.absolutePath)
                    ) {
                        val canonical =
                            runCatching { child.canonicalPath }.getOrElse { child.absolutePath }
                        if (visitedPaths.add(canonical)) {
                            queue.addLast(child to (depth + 1))
                        }
                    }
                } else if (child.isFile) {
                    val uri = uriForFile(child) ?: continue
                    results +=
                        ScannedFileCandidate(
                            uriString = uri,
                            displayName = child.name,
                            sizeBytes = child.length(),
                            lastModifiedMillis = child.lastModified(),
                        )
                }
            }
        }
        return results
    }

    private sealed interface SafChildEntry {
        data class File(val candidate: ScannedFileCandidate) : SafChildEntry

        data class Directory(
            val documentId: String,
            val displayName: String,
            val documentUri: Uri,
        ) : SafChildEntry
    }

    private fun readEntry(
        cursor: Cursor,
        treeUri: Uri,
        columns: SafDocumentColumns,
    ): SafChildEntry? {
        val docId =
            if (columns.idIdx >= 0 && !cursor.isNull(columns.idIdx)) {
                cursor.getString(columns.idIdx)
            } else {
                return null
            }
        val displayName =
            if (columns.nameIdx >= 0 && !cursor.isNull(columns.nameIdx)) {
                cursor.getString(columns.nameIdx)
            } else {
                return null
            }
        val mime =
            if (columns.mimeIdx >= 0 && !cursor.isNull(columns.mimeIdx)) {
                cursor.getString(columns.mimeIdx)
            } else {
                ""
            }
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
            return SafChildEntry.Directory(
                documentId = docId,
                displayName = displayName,
                documentUri = documentUri,
            )
        }
        val sizeBytes =
            if (columns.sizeIdx >= 0 && !cursor.isNull(columns.sizeIdx)) {
                cursor.getLong(columns.sizeIdx)
            } else {
                0L
            }
        val lastModified =
            if (columns.modifiedIdx >= 0 && !cursor.isNull(columns.modifiedIdx)) {
                cursor.getLong(columns.modifiedIdx)
            } else {
                0L
            }
        return SafChildEntry.File(
            ScannedFileCandidate(
                uriString = documentUri.toString(),
                displayName = displayName,
                sizeBytes = sizeBytes,
                lastModifiedMillis = lastModified,
            )
        )
    }

    private data class SafDocumentColumns(
        val idIdx: Int,
        val nameIdx: Int,
        val mimeIdx: Int,
        val sizeIdx: Int,
        val modifiedIdx: Int,
    ) {
        companion object {
            fun from(cursor: Cursor): SafDocumentColumns =
                SafDocumentColumns(
                    idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                    nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE),
                    sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE),
                    modifiedIdx =
                        cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                )
        }
    }
}
