package me.rerere.awara.data.download

import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call

/**
 * 下载任务并发互斥锁、活跃 HTTP 请求与执行授权注册中心。
 *
 * 将命令锁、传输锁、连接跟踪、请求组与执行授权集中于同一并发原语仓库，
 * 供入队、恢复/暂停/取消、调度、启动核对与后台 Worker 共享。内容只在内存里，进程重启后清空。
 */
internal class DownloadExecutionRegistry {
    private val commandLocks = ConcurrentHashMap<String, Mutex>()
    private val transferLocks = ConcurrentHashMap<String, Mutex>()
    private val activeCalls = ConcurrentHashMap<String, DownloadManager.ActiveCallGroup>()
    private val authorizedTasks = ConcurrentHashMap.newKeySet<String>()
    private val startingWorks = MutableStateFlow<Set<String>>(emptySet())

    /** 内存管理的下载活动连接注册中心（按任务及代次隔离）。 */
    val connectionRegistry = DownloadConnectionRegistry()

    /** 获取指定任务的命令互斥锁（保护入队、暂停、恢复、取消与核对等控制面操作）。 */
    fun getCommandMutex(taskId: String): Mutex = commandLocks.computeIfAbsent(taskId) { Mutex() }

    /** 获取指定任务的传输互斥锁（串行化下载数据流读写与断点状态交接）。 */
    fun getTransferMutex(taskId: String): Mutex = transferLocks.computeIfAbsent(taskId) { Mutex() }

    /** 允许任务在这次运行期间自动开始。「自动开始未完成的下载任务」关着时，没得到允许的任务轮到了也不会下载。 */
    fun authorizeExecution(taskId: String) {
        authorizedTasks.add(taskId)
    }

    /** 任务这次运行期间是否允许自动开始。 */
    fun isExecutionAuthorized(taskId: String): Boolean = taskId in authorizedTasks

    /** 收回允许，之后要重新得到允许才会自动开始。 */
    fun revokeExecutionAuthorization(taskId: String) {
        authorizedTasks.remove(taskId)
    }

    /** 作业已经派出去，还没进入前台服务。 */
    fun markWorkStarting(workId: String) {
        startingWorks.update { it + workId }
    }

    /** 作业已经进入前台服务，或者不会再进了。 */
    fun markWorkStarted(workId: String) {
        startingWorks.update { it - workId }
    }

    /** 等派出去的作业都进入前台服务，最多等 [timeout]。等不到的不再等，不然以后每次都要等满。 */
    suspend fun awaitStartingWorks(timeout: Duration) {
        val waiting = startingWorks.value
        val allStarted = withTimeoutOrNull(timeout) { startingWorks.first { it.isEmpty() } }
        if (allStarted == null) startingWorks.update { it - waiting }
    }

    /** 在传输锁内开始新一代请求组，旧 Worker 完全退出后才能替换。 */
    fun beginActiveCalls(taskId: String) {
        activeCalls.put(taskId, DownloadManager.ActiveCallGroup())?.cancel()
    }

    /** 登记指定任务的活跃 HTTP 请求以支持即时中断。 */
    fun registerActiveCall(taskId: String, call: Call) {
        activeCalls.computeIfAbsent(taskId) { DownloadManager.ActiveCallGroup() }.register(call)
    }

    /** 注销已完成的 HTTP 请求。 */
    fun unregisterActiveCall(taskId: String, call: Call) {
        activeCalls[taskId]?.unregister(call)
    }

    /** 所有子传输已经退出后释放并清理请求组，避免取消状态被迟到请求绕过。 */
    fun finishActiveCalls(taskId: String) {
        activeCalls.remove(taskId)?.cancel()
    }

    /** 立即归零指定任务连接快照并中止所有活跃 HTTP 请求。 */
    fun cancelActiveCall(taskId: String) {
        connectionRegistry.resetTask(taskId)
        activeCalls.computeIfAbsent(taskId) { DownloadManager.ActiveCallGroup() }.cancel()
    }
}
