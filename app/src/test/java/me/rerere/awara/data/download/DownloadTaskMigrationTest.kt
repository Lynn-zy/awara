package me.rerere.awara.data.download

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.di.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 从没有下载顺序的第 14 版数据库升级上来。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DownloadTaskMigrationTest {
    @Test
    fun existingTasksAreKeptAndOrderedByCreationTime() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        createVersion14(context.getDatabasePath(NAME)).use { old ->
            old.insertTask("newest", createdAt = 300, status = "PAUSED", downloadedBytes = 10)
            old.insertTask("oldest", createdAt = 100, status = "RUNNING", downloadedBytes = 64)
            old.insertTask("middle", createdAt = 200, status = "FAILED", downloadedBytes = 0)
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
        try {
            val tasks = database.downloadTaskDao().getAllTasksList()

            assertEquals(listOf("oldest", "middle", "newest"), tasks.map { it.resourceId })
            assertEquals(listOf(0L, 1L, 2L), tasks.map { it.position })
            // 断点续传要用的都还在
            val oldest = tasks.first()
            assertEquals(DownloadTaskStatus.RUNNING, oldest.status)
            assertEquals(64L, oldest.downloadedBytes)
            assertEquals(1_000L, oldest.totalBytes)
            assertEquals("etag-oldest", oldest.validator)
            assertEquals("work-oldest", oldest.workId)
        } finally {
            database.close()
        }
    }

    /** 照导出的第 14 版结构建库，和用户手机上旧版本留下的一样。 */
    private fun createVersion14(path: File): SQLiteDatabase {
        path.parentFile?.mkdirs()
        val schema =
            Json.parseToJsonElement(
                    File("schemas/me.rerere.awara.di.AppDatabase/14.json").readText()
                )
                .jsonObject
                .getValue("database")
                .jsonObject
        val database = SQLiteDatabase.openOrCreateDatabase(path, null)
        for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
            val table = entity.getValue("tableName").jsonPrimitive.content
            val statements =
                listOf(entity) + entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
            for (statement in statements) {
                database.execSQL(
                    statement
                        .getValue("createSql")
                        .jsonPrimitive
                        .content
                        .replace("\${TABLE_NAME}", table)
                )
            }
        }
        schema.getValue("setupQueries").jsonArray.forEach {
            database.execSQL(it.jsonPrimitive.content)
        }
        database.version = 14
        return database
    }

    private fun SQLiteDatabase.insertTask(
        name: String,
        createdAt: Long,
        status: String,
        downloadedBytes: Long,
    ) {
        val columns =
            mapOf(
                "taskId" to "task-$name",
                "resourceId" to name,
                "title" to name,
                "url" to "https://cdn.iwara.tv/download?filename=$name.mp4",
                "thumbnail" to "",
                "directoryUri" to "",
                "authorId" to "",
                "authorName" to "",
                "authorAvatar" to "",
                "status" to status,
                "validator" to "etag-$name",
                "workId" to "work-$name",
                "destinationUri" to "",
            )
        val values =
            ContentValues().apply {
                columns.forEach { (column, value) -> put(column, value) }
                put("createdAt", createdAt)
                put("downloadedBytes", downloadedBytes)
                put("totalBytes", 1_000L)
            }
        insertOrThrow("download_tasks", null, values)
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
