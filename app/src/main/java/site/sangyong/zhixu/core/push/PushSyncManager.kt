package site.sangyong.zhixu.core.push

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import site.sangyong.zhixu.data.model.PushDeviceRegisterRequest
import site.sangyong.zhixu.data.repository.ZhixuRepository
import site.sangyong.zhixu.ui.agent.RunningAgentBanner
import kotlin.coroutines.resume

data class PushRegistrationStatus(
    val hasToken: Boolean = false,
    val synced: Boolean = false,
    val serverSupported: Boolean? = null,
    val lastError: String? = null,
    val lastSyncedAtMs: Long? = null
)

class PushSyncManager(
    private val context: Context,
    private val repo: ZhixuRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private var speakerWatcherJob: Job? = null
    private val knownSpeakerSids = linkedSetOf<String>()
    private var speakerBaselineReady = false
    private val recentlyNotifiedTags = linkedMapOf<String, Long>()

    private val _status = MutableStateFlow(PushRegistrationStatus())
    val status: StateFlow<PushRegistrationStatus> = _status.asStateFlow()

    @Volatile
    var isAppInForeground: Boolean = false

    @Volatile
    var isAgentScreenVisible: Boolean = false

    @Volatile
    var activeConversationId: String? = null

    @Volatile
    var activeTaskId: String? = null

    @Volatile
    var activeSpeakerSid: String? = null

    @Volatile
    private var cachedNotifySpeakerLive: Boolean = true

    init {
        scope.launch {
            repo.prefs.appSettingsFlow.collect { s ->
                cachedNotifySpeakerLive = s.notifySpeakerLive
            }
        }
    }

    fun syncRegistrationIfAuthenticated() {
        scope.launch {
            syncMutex.withLock {
                val username = runCatching { repo.currentUsername() }.getOrNull()
                if (username.isNullOrBlank()) return@withLock

                val fetchedToken = fetchFcmTokenOrNull()
                val token = if (!fetchedToken.isNullOrBlank()) {
                    repo.prefs.setFcmToken(fetchedToken)
                    fetchedToken
                } else {
                    repo.prefs.getFcmToken().orEmpty()
                }
                if (token.isBlank()) {
                    _status.value = _status.value.copy(hasToken = false, synced = false)
                    return@withLock
                }

                val deviceId = repo.prefs.getOrCreatePushDeviceId()
                val settings = repo.prefs.getAppSettings()
                _status.value = _status.value.copy(hasToken = true)

                runCatching {
                    repo.registerPushDevice(
                        PushDeviceRegisterRequest(
                            token = token,
                            deviceId = deviceId,
                            platform = "android",
                            notifyAgent = settings.notifyAgentResult,
                            notifySpeaker = settings.notifySpeakerLive
                        )
                    )
                }.onSuccess {
                    _status.value = PushRegistrationStatus(
                        hasToken = true,
                        synced = true,
                        serverSupported = true,
                        lastError = null,
                        lastSyncedAtMs = System.currentTimeMillis()
                    )
                }.onFailure { err ->
                    val code = (err as? HttpException)?.code()
                    val unsupported = code in setOf(404, 405, 501)
                    val formatted = if (unsupported) null else repo.network.formatThrowable(err)
                    _status.value = PushRegistrationStatus(
                        hasToken = true,
                        synced = false,
                        serverSupported = if (unsupported) false else _status.value.serverSupported,
                        lastError = formatted,
                        lastSyncedAtMs = _status.value.lastSyncedAtMs
                    )
                }
            }
        }
    }

    fun onNewToken(token: String) {
        if (token.isBlank()) return
        scope.launch {
            repo.prefs.setFcmToken(token)
            _status.value = _status.value.copy(hasToken = true)
            syncRegistrationIfAuthenticated()
        }
    }

    fun onLogout() {
        stopForegroundSpeakerWatcher()
        knownSpeakerSids.clear()
        speakerBaselineReady = false
        synchronized(recentlyNotifiedTags) { recentlyNotifiedTags.clear() }
        _status.value = PushRegistrationStatus()
    }

    private fun markAndCheckShouldNotify(tag: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val ttlMs = 300_000L
        return synchronized(recentlyNotifiedTags) {
            val iter = recentlyNotifiedTags.entries.iterator()
            while (iter.hasNext()) {
                if (nowMs - iter.next().value > ttlMs) iter.remove()
            }
            val prev = recentlyNotifiedTags[tag]
            if (prev != null && nowMs - prev <= ttlMs) {
                false
            } else {
                recentlyNotifiedTags[tag] = nowMs
                true
            }
        }
    }

    fun sendTestNotification(): Boolean {
        if (!ZhixuNotificationHelper.hasNotificationPermission(context)) return false
        ZhixuNotificationHelper.showPushNotification(
            context,
            PushNotificationLogic.testNotificationPayload()
        )
        return true
    }

    fun startForegroundSpeakerWatcher() {
        if (speakerWatcherJob?.isActive == true) return
        speakerWatcherJob = scope.launch {
            delay(4_000L)
            while (isActive && isAppInForeground) {
                val username = runCatching { repo.currentUsername() }.getOrNull()
                if (!username.isNullOrBlank() && cachedNotifySpeakerLive) {
                    val sessions = runCatching { repo.getActiveSpeakerSessions() }.getOrNull()
                    if (sessions != null) {
                        val liveIds = sessions.map { it.id }.toSet()
                        knownSpeakerSids.retainAll(liveIds)
                        if (!speakerBaselineReady) {
                            knownSpeakerSids.addAll(liveIds)
                            speakerBaselineReady = true
                        } else {
                            for (session in sessions) {
                                if (knownSpeakerSids.add(session.id)) {
                                    val payload = PushNotificationLogic.fromActiveSpeakerSession(session)
                                    if (payload != null && activeSpeakerSid != session.id &&
                                        markAndCheckShouldNotify(PushNotificationLogic.notificationTag(payload))
                                    ) {
                                        ZhixuNotificationHelper.showPushNotification(context, payload)
                                    }
                                }
                            }
                        }
                    }
                }
                delay(12_000L)
            }
        }
    }

    fun stopForegroundSpeakerWatcher() {
        speakerWatcherJob?.cancel()
        speakerWatcherJob = null
    }

    fun notifyLocalAgentCompletion(banner: RunningAgentBanner) {
        scope.launch {
            if (!PushNotificationLogic.shouldEmitLocalAgentFallback(isAppInForeground, _status.value.synced)) {
                return@launch
            }
            val settings = runCatching { repo.prefs.getAppSettings() }.getOrNull() ?: return@launch
            if (!settings.notifyAgentResult) return@launch
            val payload = PushNotificationLogic.fromCompletedBanner(banner) ?: return@launch
            val suppressed = PushNotificationLogic.shouldSuppressInForeground(
                payload = payload,
                isAppInForeground = isAppInForeground,
                isAgentScreenVisible = isAgentScreenVisible,
                activeConversationId = activeConversationId,
                activeTaskId = activeTaskId,
                activeSpeakerSid = activeSpeakerSid
            )
            if (!suppressed && markAndCheckShouldNotify(PushNotificationLogic.notificationTag(payload))) {
                ZhixuNotificationHelper.showPushNotification(context, payload)
            }
        }
    }

    fun handleRemoteMessage(
        data: Map<String, String>,
        fallbackTitle: String?,
        fallbackBody: String?,
        onAgentDoneInForeground: () -> Unit = {}
    ) {
        val payload = PushNotificationLogic.parseDataMap(data, fallbackTitle, fallbackBody) ?: return
        scope.launch {
            val settings = runCatching { repo.prefs.getAppSettings() }.getOrNull() ?: return@launch
            val allowed = when (payload.type) {
                PushNotificationLogic.TYPE_AGENT_DONE -> settings.notifyAgentResult
                PushNotificationLogic.TYPE_SPEAKER_STARTED -> settings.notifySpeakerLive
                else -> true
            }
            if (!allowed) return@launch

            if (payload.type == PushNotificationLogic.TYPE_SPEAKER_STARTED && payload.sid.isNotBlank()) {
                knownSpeakerSids.add(payload.sid)
            }
            if (payload.type == PushNotificationLogic.TYPE_AGENT_DONE && isAppInForeground) {
                onAgentDoneInForeground()
            }

            val suppressed = PushNotificationLogic.shouldSuppressInForeground(
                payload = payload,
                isAppInForeground = isAppInForeground,
                isAgentScreenVisible = isAgentScreenVisible,
                activeConversationId = activeConversationId,
                activeTaskId = activeTaskId,
                activeSpeakerSid = activeSpeakerSid
            )
            if (!suppressed && markAndCheckShouldNotify(PushNotificationLogic.notificationTag(payload))) {
                ZhixuNotificationHelper.showPushNotification(context, payload)
            }
        }
    }

    private suspend fun fetchFcmTokenOrNull(): String? = suspendCancellableCoroutine { cont ->
        val started = runCatching {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (!cont.isActive) return@addOnCompleteListener
                val result = if (task.isSuccessful) task.result else null
                cont.resume(result)
            }
        }
        if (started.isFailure && cont.isActive) {
            cont.resume(null)
        }
    }
}
