package site.sangyong.zhixu.core.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.ui.agent.AgentBannerStatus
import site.sangyong.zhixu.ui.agent.RunningAgentBanner

class PushNotificationLogicTest {

    @Test
    fun `parses agent_done payload and builds route and channel`() {
        val data = mapOf(
            "type" to "agent_done",
            "task_id" to "task_123",
            "conversation_id" to "conv_456",
            "state" to "ready",
            "title" to "LightMem 组会"
        )
        val payload = PushNotificationLogic.parseDataMap(data)
        assertNotNull(payload)
        assertEquals("演示稿件已生成", payload!!.title)
        assertTrue(payload.body.contains("LightMem 组会"))
        assertEquals(PushNotificationLogic.CHANNEL_AGENT_RESULT, PushNotificationLogic.channelFor(payload))
        assertEquals("agent:task_123", PushNotificationLogic.notificationTag(payload))

        val route = PushNotificationLogic.routeFromDataMap(data)
        assertEquals(NotificationRoute.AgentTask("task_123", "conv_456"), route)
    }

    @Test
    fun `parses speaker_started payload only when has_notes is true`() {
        val withNotes = mapOf(
            "type" to "speaker_started",
            "sid" to "sid_999",
            "title" to "Transformer 综述",
            "has_notes" to "true"
        )
        val payload = PushNotificationLogic.parseDataMap(withNotes)
        assertNotNull(payload)
        assertEquals(PushNotificationLogic.CHANNEL_SPEAKER_LIVE, PushNotificationLogic.channelFor(payload!!))
        assertEquals("speaker:sid_999", PushNotificationLogic.notificationTag(payload))
        assertEquals(NotificationRoute.SpeakerSession("sid_999"), PushNotificationLogic.routeFromDataMap(withNotes))

        val withoutNotes = withNotes + ("has_notes" to "false")
        assertNull(PushNotificationLogic.parseDataMap(withoutNotes))
    }

    @Test
    fun `foreground suppression hides notification only when user is already on target screen`() {
        val agentPayload = PushNotificationLogic.parseDataMap(
            mapOf("type" to "agent_done", "task_id" to "t1", "conversation_id" to "c1")
        )!!
        assertFalse(
            PushNotificationLogic.shouldSuppressInForeground(
                payload = agentPayload,
                isAppInForeground = true,
                isAgentScreenVisible = false,
                activeConversationId = "c1",
                activeTaskId = "t1",
                activeSpeakerSid = null
            )
        )
        assertTrue(
            PushNotificationLogic.shouldSuppressInForeground(
                payload = agentPayload,
                isAppInForeground = true,
                isAgentScreenVisible = true,
                activeConversationId = "c1",
                activeTaskId = null,
                activeSpeakerSid = null
            )
        )
        assertFalse(
            PushNotificationLogic.shouldSuppressInForeground(
                payload = agentPayload,
                isAppInForeground = false,
                isAgentScreenVisible = true,
                activeConversationId = "c1",
                activeTaskId = "t1",
                activeSpeakerSid = null
            )
        )

        val speakerPayload = PushNotificationLogic.parseDataMap(
            mapOf("type" to "speaker_started", "sid" to "sid_1", "has_notes" to "true")
        )!!
        assertTrue(
            PushNotificationLogic.shouldSuppressInForeground(
                payload = speakerPayload,
                isAppInForeground = true,
                isAgentScreenVisible = false,
                activeConversationId = null,
                activeTaskId = null,
                activeSpeakerSid = "sid_1"
            )
        )
        assertFalse(
            PushNotificationLogic.shouldSuppressInForeground(
                payload = speakerPayload,
                isAppInForeground = true,
                isAgentScreenVisible = false,
                activeConversationId = null,
                activeTaskId = null,
                activeSpeakerSid = "sid_other"
            )
        )
    }

    @Test
    fun `builds local fallback payload from completed or failed banner`() {
        val completed = RunningAgentBanner(
            conversationId = "c_1",
            taskId = "t_1",
            title = "论文实验对比",
            stageLabel = "结果已生成 · 点击查看详情",
            startedAtMs = 1000L,
            serverElapsedSec = 9,
            status = AgentBannerStatus.COMPLETED,
            taskState = "answered"
        )
        val payload = PushNotificationLogic.fromCompletedBanner(completed)
        assertNotNull(payload)
        assertEquals("AI 助手已完成", payload!!.title)
        assertEquals("agent:t_1", PushNotificationLogic.notificationTag(payload))

        val cancelled = completed.copy(status = AgentBannerStatus.CANCELLED, taskState = "cancelled")
        assertNull(PushNotificationLogic.fromCompletedBanner(cancelled))

        val defaults = AppSettings()
        assertTrue(defaults.notifyAgentResult)
        assertTrue(defaults.notifySpeakerLive)
    }

    @Test
    fun `builds speaker payload from ActiveSpeakerSession only when hasNotes is true`() {
        val withNotes = ActiveSpeakerSession(
            id = "sid_live",
            title = "Attention Mechanism",
            hasNotes = true
        )
        val payload = PushNotificationLogic.fromActiveSpeakerSession(withNotes)
        assertNotNull(payload)
        assertEquals("speaker:sid_live", PushNotificationLogic.notificationTag(payload!!))
        assertEquals(PushNotificationLogic.CHANNEL_SPEAKER_LIVE, PushNotificationLogic.channelFor(payload))

        assertNull(PushNotificationLogic.fromActiveSpeakerSession(withNotes.copy(hasNotes = false)))
        assertNull(PushNotificationLogic.fromActiveSpeakerSession(withNotes.copy(hasNotes = null)))
    }

    @Test
    fun `defers background agent notification to FCM when synced and matches SDK notification id 0`() {
        assertEquals(0, PushNotificationLogic.NOTIFICATION_ID_TAGGED)
        assertTrue(PushNotificationLogic.pendingIntentRequestCode("agent:t_1") != 0)
        assertFalse(PushNotificationLogic.shouldEmitLocalAgentFallback(isAppInForeground = false, isPushSynced = true))
        assertTrue(PushNotificationLogic.shouldEmitLocalAgentFallback(isAppInForeground = false, isPushSynced = false))
        assertTrue(PushNotificationLogic.shouldEmitLocalAgentFallback(isAppInForeground = true, isPushSynced = true))
    }
}
