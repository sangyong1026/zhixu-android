package site.sangyong.zhixu.core.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import site.sangyong.zhixu.ZhixuApp

class ZhixuFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        (applicationContext as? ZhixuApp)?.pushSyncManager?.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val app = applicationContext as? ZhixuApp ?: return
        app.pushSyncManager.handleRemoteMessage(
            data = message.data,
            fallbackTitle = message.notification?.title,
            fallbackBody = message.notification?.body,
            onAgentDoneInForeground = { app.agentCoordinator.resyncRunningTaskOnResume() }
        )
    }
}
