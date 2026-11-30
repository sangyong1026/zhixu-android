package site.sangyong.zhixu.core.push

import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.ui.agent.AgentBannerStatus
import site.sangyong.zhixu.ui.agent.RunningAgentBanner

sealed interface NotificationRoute {
    data class AgentTask(val taskId: String, val conversationId: String = "") : NotificationRoute
    data class SpeakerSession(val sid: String) : NotificationRoute
}

data class PushPayload(
    val type: String,
    val title: String,
    val body: String,
    val taskId: String = "",
    val conversationId: String = "",
    val state: String = "",
    val sid: String = "",
    val hasNotes: Boolean = true
)

/**
 * Pure push payload parsing, foreground suppression, deduplication tags, and deep-link routing.
 */
object PushNotificationLogic {
    const val CHANNEL_AGENT_RESULT = "zhixu_agent_result"
    const val CHANNEL_SPEAKER_LIVE = "zhixu_speaker_live"

    const val TYPE_AGENT_DONE = "agent_done"
    const val TYPE_SPEAKER_STARTED = "speaker_started"

    const val KEY_TYPE = "type"
    const val KEY_TASK_ID = "task_id"
    const val KEY_CONVERSATION_ID = "conversation_id"
    const val KEY_STATE = "state"
    const val KEY_TITLE = "title"
    const val KEY_SID = "sid"
    const val KEY_HAS_NOTES = "has_notes"

    fun parseDataMap(
        data: Map<String, String>,
        fallbackTitle: String? = null,
        fallbackBody: String? = null
    ): PushPayload? {
        val type = data[KEY_TYPE]?.trim().orEmpty()
        val rawTitle = data[KEY_TITLE]?.trim().orEmpty()
        return when (type) {
            TYPE_AGENT_DONE -> {
                val taskId = data[KEY_TASK_ID]?.trim().orEmpty()
                val conversationId = data[KEY_CONVERSATION_ID]?.trim().orEmpty()
                if (taskId.isEmpty() && conversationId.isEmpty()) return null
                val state = data[KEY_STATE]?.trim().orEmpty().ifEmpty { "answered" }
                val defaultTitle = when (state) {
                    "failed" -> "AI 任务已暂停"
                    "ready" -> "演示稿件已生成"
                    "outline_ready" -> "演示提纲已就绪"
                    "proposal_ready" -> "修改建议已就绪"
                    "applied" -> "稿件修改已应用"
                    else -> "AI 助手已完成"
                }
                val defaultBody = buildString {
                    if (rawTitle.isNotEmpty()) {
                        append(rawTitle.take(40))
                        append(" · ")
                    }
                    append(
                        when (state) {
                            "failed" -> "请点击查看详情或重试"
                            "ready" -> "演示稿件已就绪，点击查看"
                            "outline_ready" -> "提纲已生成，点击确认"
                            else -> "结果已生成，点击查看"
                        }
                    )
                }
                PushPayload(
                    type = TYPE_AGENT_DONE,
                    title = fallbackTitle?.trim().takeIf { !it.isNullOrEmpty() } ?: defaultTitle,
                    body = fallbackBody?.trim().takeIf { !it.isNullOrEmpty() } ?: defaultBody,
                    taskId = taskId,
                    conversationId = conversationId.ifEmpty { taskId },
                    state = state
                )
            }

            TYPE_SPEAKER_STARTED -> {
                val sid = data[KEY_SID]?.trim().orEmpty()
                if (sid.isEmpty()) return null
                val rawHasNotes = data[KEY_HAS_NOTES]?.trim()?.lowercase()
                val hasNotes = when (rawHasNotes) {
                    "false", "0", "no" -> false
                    else -> true
                }
                if (!hasNotes) return null
                val defaultBody = if (rawTitle.isNotEmpty()) {
                    "${rawTitle.take(44)} · 点击进入随身讲稿"
                } else {
                    "电脑端正在演示，点击进入随身讲稿"
                }
                PushPayload(
                    type = TYPE_SPEAKER_STARTED,
                    title = fallbackTitle?.trim().takeIf { !it.isNullOrEmpty() } ?: "电脑已开始放映 · 有可用讲稿",
                    body = fallbackBody?.trim().takeIf { !it.isNullOrEmpty() } ?: defaultBody,
                    sid = sid,
                    hasNotes = true
                )
            }

            else -> null
        }
    }

    fun routeFromDataMap(data: Map<String, String>): NotificationRoute? {
        return when (data[KEY_TYPE]?.trim()) {
            TYPE_AGENT_DONE -> {
                val tid = data[KEY_TASK_ID]?.trim().orEmpty()
                val cid = data[KEY_CONVERSATION_ID]?.trim().orEmpty()
                val resolvedTask = tid.ifEmpty { cid }
                if (resolvedTask.isEmpty()) null
                else NotificationRoute.AgentTask(taskId = resolvedTask, conversationId = cid.ifEmpty { resolvedTask })
            }
            TYPE_SPEAKER_STARTED -> {
                val sid = data[KEY_SID]?.trim().orEmpty()
                if (sid.isEmpty()) null else NotificationRoute.SpeakerSession(sid)
            }
            else -> {
                val sid = data[KEY_SID]?.trim().orEmpty()
                if (sid.isNotEmpty()) return NotificationRoute.SpeakerSession(sid)
                val tid = data[KEY_TASK_ID]?.trim().orEmpty()
                val cid = data[KEY_CONVERSATION_ID]?.trim().orEmpty()
                val resolved = tid.ifEmpty { cid }
                if (resolved.isNotEmpty()) NotificationRoute.AgentTask(resolved, cid.ifEmpty { resolved }) else null
            }
        }
    }

    fun shouldSuppressInForeground(
        payload: PushPayload,
        isAppInForeground: Boolean,
        isAgentScreenVisible: Boolean,
        activeConversationId: String?,
        activeTaskId: String?,
        activeSpeakerSid: String?
    ): Boolean {
        if (!isAppInForeground) return false
        return when (payload.type) {
            TYPE_AGENT_DONE -> {
                if (!isAgentScreenVisible) return false
                val targetIds = setOfNotNull(
                    payload.taskId.takeIf { it.isNotEmpty() },
                    payload.conversationId.takeIf { it.isNotEmpty() }
                )
                if (targetIds.isEmpty()) return false
                (activeConversationId != null && activeConversationId in targetIds) ||
                    (activeTaskId != null && activeTaskId in targetIds)
            }
            TYPE_SPEAKER_STARTED -> {
                payload.sid.isNotEmpty() && activeSpeakerSid == payload.sid
            }
            else -> false
        }
    }

    fun channelFor(payload: PushPayload): String = when (payload.type) {
        TYPE_SPEAKER_STARTED -> CHANNEL_SPEAKER_LIVE
        else -> CHANNEL_AGENT_RESULT
    }

    fun notificationTag(payload: PushPayload): String = when (payload.type) {
        TYPE_SPEAKER_STARTED -> "speaker:${payload.sid}"
        TYPE_AGENT_DONE -> "agent:${payload.taskId.ifBlank { payload.conversationId }}"
        else -> "zhixu:${payload.type}"
    }

    /**
     * Firebase Messaging Android SDK posts tray notifications with `(tag, id = 0)`.
     * Using the exact same id ensures local fallback updates/replaces the FCM tray entry
     * instead of stacking a second notification card, and cancel(tag, 0) clears both.
     */
    const val NOTIFICATION_ID_TAGGED = 0

    fun pendingIntentRequestCode(tag: String): Int = tag.hashCode().let { if (it == 0) 1001 else it }

    fun shouldEmitLocalAgentFallback(
        isAppInForeground: Boolean,
        isPushSynced: Boolean
    ): Boolean = isAppInForeground || !isPushSynced

    fun fromCompletedBanner(banner: RunningAgentBanner): PushPayload? {
        val (title, stateDesc) = when (banner.status) {
            AgentBannerStatus.COMPLETED -> when (banner.taskState) {
                "ready" -> "演示稿件已生成" to "演示稿件已就绪，点击查看"
                "outline_ready" -> "演示提纲已就绪" to "提纲已生成，点击确认"
                "proposal_ready" -> "修改建议已就绪" to "修改建议已就绪，点击查看"
                "applied" -> "稿件修改已应用" to "修改已应用，点击查看"
                else -> "AI 助手已完成" to "结果已生成，点击查看"
            }
            AgentBannerStatus.FAILED -> "AI 任务已暂停" to "请点击查看详情或重试"
            AgentBannerStatus.RUNNING, AgentBannerStatus.CANCELLED -> return null
        }
        val cleanTitle = banner.title.trim()
        val body = if (cleanTitle.isNotEmpty()) "${cleanTitle.take(40)} · $stateDesc" else stateDesc
        return PushPayload(
            type = TYPE_AGENT_DONE,
            title = title,
            body = body,
            taskId = banner.taskId,
            conversationId = banner.conversationId,
            state = banner.taskState
        )
    }

    fun fromActiveSpeakerSession(session: ActiveSpeakerSession): PushPayload? {
        if (session.id.isBlank() || session.hasNotes != true) return null
        val displayTitle = session.title.trim().ifBlank { "演示文稿" }.take(44)
        return PushPayload(
            type = TYPE_SPEAKER_STARTED,
            title = "电脑已开始放映 · 有可用讲稿",
            body = "$displayTitle · 点击进入随身讲稿",
            sid = session.id,
            hasNotes = true
        )
    }

    fun testNotificationPayload(): PushPayload = PushPayload(
        type = TYPE_AGENT_DONE,
        title = "知序通知测试",
        body = "如果你看到这条横幅，说明系统通知与悬浮权限正常",
        taskId = "test_notification",
        conversationId = "",
        state = "answered"
    )
}
