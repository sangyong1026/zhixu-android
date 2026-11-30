package site.sangyong.zhixu.ui.agent

import site.sangyong.zhixu.core.util.currentEpochMillis
import site.sangyong.zhixu.data.model.AgentConversationSummary
import site.sangyong.zhixu.data.model.AgentOutputParser
import site.sangyong.zhixu.data.model.AgentTaskDto

enum class AgentBannerStatus {
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class RunningAgentBanner(
    val conversationId: String,
    val taskId: String,
    val title: String,
    val stageLabel: String,
    val startedAtMs: Long,
    val serverElapsedSec: Int,
    val status: AgentBannerStatus = AgentBannerStatus.RUNNING,
    val taskState: String = "running",
    val completedAtMs: Long? = null
) {
    val isRunning: Boolean
        get() = status == AgentBannerStatus.RUNNING

    val isCompleted: Boolean
        get() = status == AgentBannerStatus.COMPLETED

    val isFailed: Boolean
        get() = status == AgentBannerStatus.FAILED

    val isCancelled: Boolean
        get() = status == AgentBannerStatus.CANCELLED
}

/**
 * Pure state transitions for the home top AI assistant status banner so background completions,
 * pauses, and cancellations stay visible until opened, viewed in the assistant tab, or dismissed.
 */
internal object AgentBannerReducer {

    fun classifyStatus(taskState: String): AgentBannerStatus? = when (taskState) {
        "running" -> AgentBannerStatus.RUNNING
        "answered", "ready", "outline_ready", "proposal_ready", "applied" -> AgentBannerStatus.COMPLETED
        "failed" -> AgentBannerStatus.FAILED
        "cancelled" -> AgentBannerStatus.CANCELLED
        else -> null
    }

    fun formatElapsedText(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return if (safe >= 60) "${safe / 60}分${safe % 60}秒" else "${safe}秒"
    }

    fun buildBanner(
        task: AgentTaskDto,
        previous: RunningAgentBanner? = null,
        nowMs: Long = currentEpochMillis()
    ): RunningAgentBanner? {
        val status = classifyStatus(task.state) ?: return null
        val convId = task.conversationId.ifBlank { task.id }
        val sameTaskPrev = previous?.takeIf { it.taskId == task.id }
        val sameConvPrev = previous?.takeIf { it.taskId == task.id || it.conversationId == convId }

        val taskElapsed = task.activity?.elapsedSeconds ?: 0
        val startedAtMs = when {
            sameTaskPrev != null -> sameTaskPrev.startedAtMs
            else -> nowMs - taskElapsed * 1000L
        }

        val resolvedElapsed = if (status == AgentBannerStatus.RUNNING) {
            maxOf(taskElapsed, sameTaskPrev?.serverElapsedSec ?: 0)
        } else {
            val wallElapsed = ((nowMs - startedAtMs) / 1000L).toInt().coerceAtLeast(0)
            maxOf(taskElapsed, sameTaskPrev?.serverElapsedSec ?: 0, wallElapsed)
        }

        val title = task.title
            .ifBlank { task.instruction.take(28) }
            .ifBlank { sameConvPrev?.title ?: "" }
            .ifBlank { if (status == AgentBannerStatus.RUNNING) "AI 任务进行中" else "AI 助手对话" }

        val stageLabel = when (status) {
            AgentBannerStatus.RUNNING -> AgentOutputParser.stageLabel(task.stage, task.activity)
            AgentBannerStatus.COMPLETED -> completedSubtitle(task.state)
            AgentBannerStatus.FAILED -> failedSubtitle(task.error)
            AgentBannerStatus.CANCELLED -> "任务已停止 · 点击查看"
        }

        val completedAtMs = when {
            status == AgentBannerStatus.RUNNING -> null
            sameTaskPrev != null && !sameTaskPrev.isRunning && sameTaskPrev.completedAtMs != null ->
                sameTaskPrev.completedAtMs
            else -> nowMs
        }

        return RunningAgentBanner(
            conversationId = convId,
            taskId = task.id,
            title = title,
            stageLabel = stageLabel,
            startedAtMs = startedAtMs,
            serverElapsedSec = resolvedElapsed,
            status = status,
            taskState = task.state,
            completedAtMs = completedAtMs
        )
    }

    fun resolveBannerOnTaskUpdate(
        currentBanner: RunningAgentBanner?,
        task: AgentTaskDto,
        isAgentScreenVisible: Boolean,
        activeConversationId: String?,
        hasBackgroundWatcher: Boolean,
        nowMs: Long = currentEpochMillis()
    ): RunningAgentBanner? {
        if (task.state == "running") {
            return buildBanner(task, currentBanner, nowMs)
        }
        val convId = task.conversationId.ifBlank { task.id }
        if (hasBackgroundWatcher && currentBanner != null && currentBanner.taskId != task.id) {
            return currentBanner
        }
        val isViewingThisTask = isAgentScreenVisible &&
            (activeConversationId == convId || activeConversationId == task.id)

        if (currentBanner != null && (currentBanner.taskId == task.id || currentBanner.conversationId == convId)) {
            if (isViewingThisTask) return null
            if (!currentBanner.isRunning && currentBanner.taskId == task.id && currentBanner.taskState == task.state) {
                return currentBanner
            }
            return buildBanner(task, currentBanner, nowMs)
        }

        if (currentBanner != null && !currentBanner.isRunning) {
            val viewingUnreadBanner = isAgentScreenVisible &&
                (activeConversationId == currentBanner.conversationId || activeConversationId == currentBanner.taskId)
            return if (viewingUnreadBanner) null else currentBanner
        }

        return null
    }

    fun resolveBannerOnConversationList(
        currentBanner: RunningAgentBanner?,
        conversations: List<AgentConversationSummary>,
        isAgentScreenVisible: Boolean,
        activeConversationId: String?,
        nowMs: Long = currentEpochMillis()
    ): RunningAgentBanner? {
        val banner = currentBanner ?: return null
        val matched = conversations.firstOrNull {
            it.id == banner.taskId || it.conversationId == banner.conversationId
        } ?: return null

        val viewingBannerConv = isAgentScreenVisible &&
            (activeConversationId == banner.conversationId || activeConversationId == banner.taskId)

        if (banner.isRunning && matched.state != "running") {
            if (viewingBannerConv) return null
            val nextStatus = classifyStatus(matched.state) ?: return null
            val frozenElapsed = ((nowMs - banner.startedAtMs) / 1000L).toInt()
                .coerceAtLeast(banner.serverElapsedSec)
            val resolvedTitle = matched.conversationTitle?.takeIf { it.isNotBlank() }
                ?: matched.title.takeIf { it.isNotBlank() && it != "新对话" }
                ?: banner.title
            return banner.copy(
                title = resolvedTitle,
                stageLabel = when (nextStatus) {
                    AgentBannerStatus.RUNNING -> banner.stageLabel
                    AgentBannerStatus.COMPLETED -> completedSubtitle(matched.state)
                    AgentBannerStatus.FAILED -> "任务已暂停 · 点击查看详情或重试"
                    AgentBannerStatus.CANCELLED -> "任务已停止 · 点击查看"
                },
                serverElapsedSec = frozenElapsed,
                status = nextStatus,
                taskState = matched.state,
                completedAtMs = nowMs
            )
        }

        if (!banner.isRunning && viewingBannerConv) {
            return null
        }

        return banner
    }

    fun resolveBannerOnAgentVisibilityChange(
        currentBanner: RunningAgentBanner?,
        visible: Boolean,
        activeConversationId: String?
    ): RunningAgentBanner? {
        if (!visible || currentBanner == null || currentBanner.isRunning) {
            return currentBanner
        }
        val viewingBannerConv = activeConversationId == currentBanner.conversationId ||
            activeConversationId == currentBanner.taskId
        return if (viewingBannerConv) null else currentBanner
    }

    private fun completedSubtitle(taskState: String): String = when (taskState) {
        "ready" -> "演示稿件已生成 · 点击查看"
        "outline_ready" -> "提纲已生成 · 点击确认"
        "proposal_ready" -> "修改建议已就绪 · 点击查看"
        "applied" -> "修改已应用 · 点击查看"
        else -> "结果已生成 · 点击查看详情"
    }

    private fun failedSubtitle(error: String?): String {
        val cleaned = error?.trim().orEmpty()
        return if (cleaned.isNotEmpty()) {
            "${cleaned.take(26)} · 点击查看"
        } else {
            "任务已暂停 · 点击查看详情或重试"
        }
    }
}
