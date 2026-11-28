package site.sangyong.zhixu.ui.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.sangyong.zhixu.data.model.AgentActivityDto
import site.sangyong.zhixu.data.model.AgentConversationSummary
import site.sangyong.zhixu.data.model.AgentTaskDto

class AgentBannerReducerTest {

    private fun runningTask(
        id: String = "task_1",
        convId: String = "conv_1",
        title: String = "检索近期论文",
        elapsedSeconds: Int = 5
    ) = AgentTaskDto(
        id = id,
        conversationId = convId,
        state = "running",
        stage = "searching_web",
        title = title,
        instruction = "帮我找几篇最新论文",
        activity = AgentActivityDto(label = "阅读公开网页", elapsedSeconds = elapsedSeconds)
    )

    private fun finishedTask(
        id: String = "task_1",
        convId: String = "conv_1",
        state: String = "answered",
        title: String = "检索近期论文",
        error: String? = null
    ) = AgentTaskDto(
        id = id,
        conversationId = convId,
        state = state,
        stage = "done",
        title = title,
        instruction = "帮我找几篇最新论文",
        error = error
    )

    @Test
    fun `running task completing while off assistant tab transitions to completed banner`() {
        val now0 = 1_700_000_000_000L
        val running = AgentBannerReducer.buildBanner(runningTask(elapsedSeconds = 4), nowMs = now0)
        assertNotNull(running)
        assertTrue(running!!.isRunning)

        val now1 = now0 + 8_000L
        val completed = AgentBannerReducer.resolveBannerOnTaskUpdate(
            currentBanner = running,
            task = finishedTask(state = "answered"),
            isAgentScreenVisible = false,
            activeConversationId = "conv_1",
            hasBackgroundWatcher = false,
            nowMs = now1
        )
        assertNotNull(completed)
        assertEquals(AgentBannerStatus.COMPLETED, completed!!.status)
        assertTrue(completed.isCompleted)
        assertEquals("结果已生成 · 点击查看详情", completed.stageLabel)
        assertEquals(12, completed.serverElapsedSec)
        assertEquals(now1, completed.completedAtMs)
    }

    @Test
    fun `ready and failed and cancelled states produce distinct banner labels off assistant tab`() {
        val running = AgentBannerReducer.buildBanner(runningTask(), nowMs = 1_000_000L)!!

        val ready = AgentBannerReducer.resolveBannerOnTaskUpdate(
            currentBanner = running,
            task = finishedTask(state = "ready"),
            isAgentScreenVisible = false,
            activeConversationId = "conv_1",
            hasBackgroundWatcher = false,
            nowMs = 1_006_000L
        )
        assertEquals(AgentBannerStatus.COMPLETED, ready!!.status)
        assertEquals("演示稿件已生成 · 点击查看", ready.stageLabel)

        val failed = AgentBannerReducer.resolveBannerOnTaskUpdate(
            currentBanner = running,
            task = finishedTask(state = "failed", error = "模型请求超时"),
            isAgentScreenVisible = false,
            activeConversationId = "conv_1",
            hasBackgroundWatcher = false,
            nowMs = 1_006_000L
        )
        assertEquals(AgentBannerStatus.FAILED, failed!!.status)
        assertEquals("模型请求超时 · 点击查看", failed.stageLabel)

        val cancelled = AgentBannerReducer.resolveBannerOnTaskUpdate(
            currentBanner = running,
            task = finishedTask(state = "cancelled"),
            isAgentScreenVisible = false,
            activeConversationId = "conv_1",
            hasBackgroundWatcher = false,
            nowMs = 1_006_000L
        )
        assertEquals(AgentBannerStatus.CANCELLED, cancelled!!.status)
        assertEquals("任务已停止 · 点击查看", cancelled.stageLabel)
    }

    @Test
    fun `task completing while user is viewing that conversation clears banner immediately`() {
        val running = AgentBannerReducer.buildBanner(runningTask(), nowMs = 1_000_000L)!!
        val next = AgentBannerReducer.resolveBannerOnTaskUpdate(
            currentBanner = running,
            task = finishedTask(state = "answered"),
            isAgentScreenVisible = true,
            activeConversationId = "conv_1",
            hasBackgroundWatcher = false,
            nowMs = 1_005_000L
        )
        assertNull(next)
    }

    @Test
    fun `switching to assistant tab clears completed banner only when viewing that conversation`() {
        val completed = AgentBannerReducer.buildBanner(
            finishedTask(id = "task_1", convId = "conv_1", state = "answered"),
            nowMs = 1_005_000L
        )!!

        // Viewing a different conversation keeps the unread banner intact
        val kept = AgentBannerReducer.resolveBannerOnAgentVisibilityChange(
            currentBanner = completed,
            visible = true,
            activeConversationId = "conv_other"
        )
        assertNotNull(kept)

        // Viewing the completed banner's conversation clears it
        val cleared = AgentBannerReducer.resolveBannerOnAgentVisibilityChange(
            currentBanner = completed,
            visible = true,
            activeConversationId = "conv_1"
        )
        assertNull(cleared)
    }

    @Test
    fun `conversation list refresh preserves completed banner, promotes finished running banner, and clears deleted`() {
        val running = AgentBannerReducer.buildBanner(runningTask(elapsedSeconds = 3), nowMs = 1_000_000L)!!

        val promoted = AgentBannerReducer.resolveBannerOnConversationList(
            currentBanner = running,
            conversations = listOf(
                AgentConversationSummary(
                    conversationId = "conv_1",
                    id = "task_1",
                    state = "answered",
                    title = "最新注意力论文"
                )
            ),
            isAgentScreenVisible = false,
            activeConversationId = "conv_1",
            nowMs = 1_009_000L
        )
        assertNotNull(promoted)
        assertEquals(AgentBannerStatus.COMPLETED, promoted!!.status)
        assertEquals("最新注意力论文", promoted.title)
        assertEquals(12, promoted.serverElapsedSec)

        // Subsequent refresh preserves completed banner while still off Agent tab
        val preserved = AgentBannerReducer.resolveBannerOnConversationList(
            currentBanner = promoted,
            conversations = listOf(
                AgentConversationSummary(
                    conversationId = "conv_1",
                    id = "task_1",
                    state = "answered",
                    title = "最新注意力论文"
                )
            ),
            isAgentScreenVisible = false,
            activeConversationId = "conv_1",
            nowMs = 1_015_000L
        )
        assertEquals(promoted, preserved)

        // Deleting conversation remotely removes banner
        val deleted = AgentBannerReducer.resolveBannerOnConversationList(
            currentBanner = preserved,
            conversations = emptyList(),
            isAgentScreenVisible = false,
            activeConversationId = "conv_1",
            nowMs = 1_020_000L
        )
        assertNull(deleted)
    }

    @Test
    fun `formatElapsedText formats seconds and minutes cleanly`() {
        assertEquals("0秒", AgentBannerReducer.formatElapsedText(0))
        assertEquals("42秒", AgentBannerReducer.formatElapsedText(42))
        assertEquals("1分5秒", AgentBannerReducer.formatElapsedText(65))
    }
}
