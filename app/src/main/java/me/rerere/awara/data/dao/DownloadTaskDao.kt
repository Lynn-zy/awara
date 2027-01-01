package me.rerere.awara.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.data.entity.DownloadTaskType

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY position")
    fun getAllTasks(): Flow<List<DownloadTask>>

    @Query("SELECT * FROM download_tasks ORDER BY position")
    suspend fun getAllTasksList(): List<DownloadTask>

    /** 正在下载、正在保存和排队的任务，按下载顺序排 */
    @Query(
        "SELECT * FROM download_tasks WHERE status IN ('QUEUED', 'RUNNING', 'SAVING') ORDER BY position"
    )
    suspend fun getQueue(): List<DownloadTask>

    @Query("SELECT * FROM download_tasks WHERE taskId = :taskId")
    suspend fun getTask(taskId: String): DownloadTask?

    @Query("SELECT * FROM download_tasks WHERE resourceId = :resourceId")
    suspend fun findByResourceId(resourceId: String): DownloadTask?

    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(task: DownloadTask)

    @Query("UPDATE download_tasks SET position = :position WHERE taskId = :taskId")
    suspend fun updatePosition(taskId: String, position: Long)

    @Query(
        "UPDATE download_tasks SET position = (SELECT MIN(position) FROM download_tasks) - 1 WHERE taskId = :taskId"
    )
    suspend fun moveToFront(taskId: String)

    @Query(
        "UPDATE download_tasks SET position = (SELECT MAX(position) FROM download_tasks) + 1 WHERE taskId = :taskId"
    )
    suspend fun moveToEnd(taskId: String)

    @Update suspend fun update(task: DownloadTask)

    @Query("DELETE FROM download_tasks WHERE taskId = :taskId") suspend fun delete(taskId: String)

    /**
     * 让任务在队列里换一代 [newWorkId]：派给新的作业，或者从下载中退回排队。旧作业之后的写入都会因为代次不符而作废。
     *
     * @return 0 表示任务已经不是 [workId] 这一代，或者已经离开队列
     */
    @Query(
        "UPDATE download_tasks SET status = 'QUEUED', workId = :newWorkId WHERE taskId = :taskId AND workId = :workId AND status IN ('QUEUED', 'RUNNING')"
    )
    suspend fun requeue(taskId: String, workId: String, newWorkId: String): Int

    // 原子操作：排队、传输或重试等待均可暂停。
    @Query(
        "UPDATE download_tasks SET status = :newStatus WHERE taskId = :taskId AND status IN ('QUEUED', 'RUNNING', 'RETRYING')"
    )
    suspend fun updateStatusFromQueuedOrRunning(taskId: String, newStatus: DownloadTaskStatus): Int

    // 原子操作：在未开启自动恢复且无授权时，将当前代 QUEUED 或 RUNNING 任务转为 PAUSED
    @Query(
        "UPDATE download_tasks SET status = 'PAUSED' WHERE taskId = :taskId AND workId = :workId AND (status = 'QUEUED' OR status = 'RUNNING')"
    )
    suspend fun pauseQueuedOrRunningTask(taskId: String, workId: String): Int

    @Query("UPDATE download_tasks SET status = :newStatus, error = :error WHERE taskId = :taskId")
    suspend fun updateStatus(
        taskId: String,
        newStatus: DownloadTaskStatus,
        error: String? = null,
    ): Int

    // CAS 状态转换：严格校验当前代 workId 以及期望状态
    @Query(
        "UPDATE download_tasks SET status = :newStatus WHERE taskId = :taskId AND workId = :workId AND status = :expectedStatus"
    )
    suspend fun compareAndSetStatus(
        taskId: String,
        workId: String,
        expectedStatus: DownloadTaskStatus,
        newStatus: DownloadTaskStatus,
    ): Int

    // 认领排队任务：仅当 workId 匹配当前代且处于 expectedStatus 时转入 newStatus
    @Query(
        "UPDATE download_tasks SET status = :newStatus WHERE taskId = :taskId AND workId = :workId AND status = :expectedStatus"
    )
    suspend fun claimTask(
        taskId: String,
        expectedStatus: DownloadTaskStatus,
        newStatus: DownloadTaskStatus,
        workId: String,
    ): Int

    // 进度写库仅允许匹配当前 generation 且处于 RUNNING 状态的任务
    @Query(
        "UPDATE download_tasks SET downloadedBytes = :downloadedBytes, totalBytes = :totalBytes WHERE taskId = :taskId AND workId = :workId AND status = 'RUNNING'"
    )
    suspend fun updateProgress(
        taskId: String,
        workId: String,
        downloadedBytes: Long,
        totalBytes: Long,
    ): Int

    @Query(
        "UPDATE download_tasks SET downloadedBytes = :downloadedBytes WHERE taskId = :taskId AND workId = :workId AND status IN ('QUEUED', 'PAUSED', 'FAILED', 'CANCELLING', 'RETRYING')"
    )
    suspend fun updateSettledBytes(taskId: String, workId: String, downloadedBytes: Long): Int

    @Query(
        "UPDATE download_tasks SET destinationUri = :destinationUri WHERE taskId = :taskId AND workId = :workId"
    )
    suspend fun updateDestinationUri(taskId: String, workId: String, destinationUri: String): Int

    // 更新校验器：严格校验当前代 workId 以及处于 RUNNING 状态
    @Query(
        "UPDATE download_tasks SET validator = :validator WHERE taskId = :taskId AND workId = :workId AND status = 'RUNNING'"
    )
    suspend fun updateValidator(taskId: String, workId: String, validator: String?): Int

    /** 签名刷新只更新正在执行的当前代任务，绝不复活已暂停、取消或删除的任务。 */
    @Query(
        "UPDATE download_tasks SET url = :url WHERE taskId = :taskId AND workId = :workId AND status = 'RUNNING'"
    )
    suspend fun updateActiveSource(taskId: String, workId: String, url: String): Int

    // 仅当前代且处于运行中或保存中时更新终态（用于系统中断或网络失败，防止覆盖用户暂停/取消或覆盖更新代）
    @Query(
        "UPDATE download_tasks SET status = :newStatus, destinationUri = :destinationUri, error = :error WHERE taskId = :taskId AND workId = :workId AND (status = 'RUNNING' OR status = 'SAVING')"
    )
    suspend fun updateWorkerTerminalState(
        taskId: String,
        workId: String,
        newStatus: DownloadTaskStatus,
        destinationUri: String,
        error: String?,
    ): Int

    @Query(
        "UPDATE download_tasks SET status = 'RETRYING', retryCount = :retryCount, destinationUri = :destinationUri, error = :error WHERE taskId = :taskId AND workId = :workId AND (status = 'RUNNING' OR status = 'SAVING')"
    )
    suspend fun markRetrying(
        taskId: String,
        workId: String,
        retryCount: Int,
        destinationUri: String,
        error: String?,
    ): Int

    @Query(
        "UPDATE download_tasks SET status = 'FAILED', error = :error WHERE taskId = :taskId AND workId = :workId AND status = 'RETRYING'"
    )
    suspend fun failRetryingTask(taskId: String, workId: String, error: String?): Int

    /** 换链时发现文件已经换了，原来下的不能再用，从头开始 */
    @Query(
        "UPDATE download_tasks SET url = :url, downloadedBytes = 0, totalBytes = -1, validator = null WHERE taskId = :taskId AND workId = :workId AND status = 'RUNNING'"
    )
    suspend fun replaceActiveSource(taskId: String, workId: String, url: String): Int

    /** 暂停、失败或等待重试的任务回到队列，位置不变 */
    @Query(
        "UPDATE download_tasks SET status = 'QUEUED', workId = :newWorkId, error = null, retryCount = :retryCount, downloadedBytes = :downloadedBytes WHERE taskId = :taskId AND workId = :workId AND status = :expectedStatus"
    )
    suspend fun returnToQueue(
        taskId: String,
        workId: String,
        expectedStatus: DownloadTaskStatus,
        newWorkId: String,
        downloadedBytes: Long,
        retryCount: Int,
    ): Int

    @Query("UPDATE download_tasks SET error = :error WHERE taskId = :taskId")
    suspend fun updateError(taskId: String, error: String?): Int

    // 重置保存中断任务为 FAILED，支持更新/保留目标 URI
    @Query(
        "UPDATE download_tasks SET status = 'FAILED', destinationUri = :destinationUri, error = :error WHERE taskId = :taskId AND status = 'SAVING'"
    )
    suspend fun resetSavingToFailed(taskId: String, destinationUri: String, error: String?): Int

    /** 作业异常退出、没来得及改状态的任务转为失败 */
    @Query(
        "UPDATE download_tasks SET status = 'FAILED', destinationUri = :destinationUri, error = :error WHERE taskId = :taskId AND workId = :workId AND status IN ('QUEUED', 'RUNNING')"
    )
    suspend fun failCrashedTask(
        taskId: String,
        workId: String,
        destinationUri: String,
        error: String,
    ): Int

    // CAS 将保存中的任务标记为已完成（保留应用更新 APK 任务卡片供用户手动安装或删除）
    @Query(
        "UPDATE download_tasks SET status = 'COMPLETED', downloadedBytes = :sizeBytes, totalBytes = :sizeBytes, destinationUri = :destinationUri, error = null WHERE taskId = :taskId AND workId = :workId AND status = 'SAVING'"
    )
    suspend fun markCompleted(
        taskId: String,
        workId: String,
        sizeBytes: Long,
        destinationUri: String,
    ): Int

    // 查询同类型下除当前任务外的已完成任务（新版本更新包落盘覆盖旧文件时清理旧记录）
    @Query(
        "SELECT * FROM download_tasks WHERE taskType = :taskType AND status = 'COMPLETED' AND taskId != :excludeTaskId"
    )
    suspend fun getOtherCompletedTasks(
        taskType: DownloadTaskType,
        excludeTaskId: String,
    ): List<DownloadTask>
}
