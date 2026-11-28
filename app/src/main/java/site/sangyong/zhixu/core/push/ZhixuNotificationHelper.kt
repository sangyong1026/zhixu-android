package site.sangyong.zhixu.core.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import site.sangyong.zhixu.MainActivity
import site.sangyong.zhixu.R

object ZhixuNotificationHelper {

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val agentChannel = NotificationChannel(
            PushNotificationLogic.CHANNEL_AGENT_RESULT,
            "AI 助手结果提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "AI 助手在后台完成回答、表格或演示稿件时发出通知"
            enableVibration(true)
        }
        val speakerChannel = NotificationChannel(
            PushNotificationLogic.CHANNEL_SPEAKER_LIVE,
            "电脑放映讲稿提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "电脑端开始演示且存在可用讲稿时通知，点击直达随身讲稿"
            enableVibration(true)
        }
        nm.createNotificationChannel(agentChannel)
        nm.createNotificationChannel(speakerChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun extractRoute(intent: Intent?): NotificationRoute? {
        val extras = intent?.extras ?: return null
        val map = mutableMapOf<String, String>()
        for (key in extras.keySet()) {
            @Suppress("DEPRECATION")
            val raw = extras.get(key)
            if (raw != null) {
                map[key] = raw.toString()
            }
        }
        return PushNotificationLogic.routeFromDataMap(map)
    }

    fun clearRouteExtras(intent: Intent?) {
        intent ?: return
        listOf(
            PushNotificationLogic.KEY_TYPE,
            PushNotificationLogic.KEY_TASK_ID,
            PushNotificationLogic.KEY_CONVERSATION_ID,
            PushNotificationLogic.KEY_STATE,
            PushNotificationLogic.KEY_TITLE,
            PushNotificationLogic.KEY_SID,
            PushNotificationLogic.KEY_HAS_NOTES
        ).forEach { intent.removeExtra(it) }
    }

    @SuppressLint("MissingPermission")
    fun showPushNotification(context: Context, payload: PushPayload) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val tag = PushNotificationLogic.notificationTag(payload)
        val requestCode = PushNotificationLogic.pendingIntentRequestCode(tag)
        val channelId = PushNotificationLogic.channelFor(payload)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(PushNotificationLogic.KEY_TYPE, payload.type)
            if (payload.taskId.isNotEmpty()) putExtra(PushNotificationLogic.KEY_TASK_ID, payload.taskId)
            if (payload.conversationId.isNotEmpty()) putExtra(PushNotificationLogic.KEY_CONVERSATION_ID, payload.conversationId)
            if (payload.state.isNotEmpty()) putExtra(PushNotificationLogic.KEY_STATE, payload.state)
            if (payload.sid.isNotEmpty()) putExtra(PushNotificationLogic.KEY_SID, payload.sid)
            putExtra(PushNotificationLogic.KEY_HAS_NOTES, payload.hasNotes.toString())
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_zhixu)
            .setColor(ContextCompat.getColor(context, R.color.zhixu_cinnabar))
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setCategory(
                if (payload.type == PushNotificationLogic.TYPE_SPEAKER_STARTED) {
                    NotificationCompat.CATEGORY_EVENT
                } else {
                    NotificationCompat.CATEGORY_MESSAGE
                }
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(
                tag,
                PushNotificationLogic.NOTIFICATION_ID_TAGGED,
                notification
            )
        }
    }

    fun cancelAgentNotification(context: Context, taskId: String?, conversationId: String? = null) {
        val nm = NotificationManagerCompat.from(context)
        listOfNotNull(
            taskId?.takeIf { it.isNotBlank() },
            conversationId?.takeIf { it.isNotBlank() }
        ).distinct().forEach { id ->
            val tag = "agent:$id"
            nm.cancel(tag, PushNotificationLogic.NOTIFICATION_ID_TAGGED)
        }
    }

    fun cancelSpeakerNotification(context: Context, sid: String?) {
        val clean = sid?.takeIf { it.isNotBlank() } ?: return
        val tag = "speaker:$clean"
        NotificationManagerCompat.from(context).cancel(tag, PushNotificationLogic.NOTIFICATION_ID_TAGGED)
    }
}
