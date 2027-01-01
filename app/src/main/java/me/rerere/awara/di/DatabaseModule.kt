package me.rerere.awara.di

import android.util.Log
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RenameColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import me.rerere.awara.data.dao.DownloadDao
import me.rerere.awara.data.dao.DownloadTaskDao
import me.rerere.awara.data.dao.HistoryDao
import me.rerere.awara.data.download.AndroidDownloadScanDataSource
import me.rerere.awara.data.download.DownloadFolderScanner
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.DownloadNamingPreferences
import me.rerere.awara.data.download.DownloadNotifications
import me.rerere.awara.data.download.DownloadScanLogger
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.download.MetadataScanFeedback
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatusConverter
import me.rerere.awara.data.entity.DownloadTaskTypeConverter
import me.rerere.awara.data.entity.HistoryItem
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val databaseModule = module {
    single { Room.databaseBuilder(androidContext(), AppDatabase::class.java, "awara.db").build() }

    single { DownloadStorage(androidContext()) }

    single { DownloadManager(androidContext(), get(), get(), get()) }

    single {
        val context = androidContext()
        DownloadFolderScanner(
            dataSource =
                AndroidDownloadScanDataSource(
                    context = context,
                    downloadStorage = get(),
                    downloadDao = get<AppDatabase>().downloadDao(),
                    mediaRepo = get(),
                ),
            onMetadataFeedback = { feedback ->
                when (feedback) {
                    is MetadataScanFeedback.Progress ->
                        DownloadNotifications.showMetadataScanProgressNotification(
                            context,
                            feedback.completed,
                            feedback.total,
                        )
                    is MetadataScanFeedback.Completed ->
                        DownloadNotifications.showMetadataScanCompleteNotification(
                            context,
                            feedback.total,
                        )
                    MetadataScanFeedback.Cancelled ->
                        DownloadNotifications.cancelMetadataScanProgressNotification(context)
                }
            },
            logger =
                DownloadScanLogger { isWarning, message, throwable ->
                    if (isWarning) {
                        Log.w("DownloadFolderScanner", message, throwable)
                    } else {
                        Log.i("DownloadFolderScanner", message)
                    }
                },
            readNamingConfig = DownloadNamingPreferences::readConfig,
        )
    }
}

@Database(
    entities = [HistoryItem::class, DownloadItem::class, DownloadTask::class],
    version = 15,
    exportSchema = true,
    autoMigrations =
        [
            AutoMigration(from = 1, to = 2),
            AutoMigration(from = 2, to = 3, spec = AppDatabase.Migration2To3::class),
            AutoMigration(from = 3, to = 4),
            AutoMigration(from = 4, to = 5),
            AutoMigration(from = 5, to = 6),
            AutoMigration(from = 6, to = 7),
            AutoMigration(from = 7, to = 8),
            AutoMigration(from = 8, to = 9),
            AutoMigration(from = 9, to = 10),
            AutoMigration(from = 10, to = 11),
            AutoMigration(from = 11, to = 12),
            AutoMigration(from = 12, to = 13),
            AutoMigration(from = 13, to = 14),
            AutoMigration(from = 14, to = 15, spec = AppDatabase.Migration14To15::class),
        ],
)
@TypeConverters(DownloadTaskStatusConverter::class, DownloadTaskTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    @RenameColumn(tableName = "downloaded_items", fromColumnName = "path", toColumnName = "uri")
    class Migration2To3 : AutoMigrationSpec

    /** 升级前没有顺序，原来的任务按创建时间排，先加入的在前面 */
    class Migration14To15 : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                UPDATE download_tasks SET position = (
                    SELECT COUNT(*) FROM download_tasks AS earlier
                    WHERE earlier.createdAt < download_tasks.createdAt
                        OR (earlier.createdAt = download_tasks.createdAt
                            AND earlier.taskId < download_tasks.taskId)
                )
                """
            )
        }
    }

    abstract fun historyDao(): HistoryDao

    abstract fun downloadDao(): DownloadDao

    abstract fun downloadTaskDao(): DownloadTaskDao
}
