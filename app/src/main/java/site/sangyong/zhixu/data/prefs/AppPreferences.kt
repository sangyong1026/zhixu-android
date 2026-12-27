package site.sangyong.zhixu.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "zhixu_prefs")

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long = Long.MAX_VALUE,
    val secure: Boolean = false,
    val httpOnly: Boolean = false
)

data class AuthBootstrapSnapshot(
    val baseUrl: String,
    val csrfToken: String,
    val username: String?,
    val cookies: List<StoredCookie>
)

class AppPreferences(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        const val DEFAULT_BASE_URL = "https://zhixu.sangyong.site"
        private val KEY_BASE_URL = stringPreferencesKey("base_url")
        private val KEY_CSRF = stringPreferencesKey("csrf_token")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_ROLE = stringPreferencesKey("role")
        private val KEY_PERMS = stringPreferencesKey("permissions_json")
        private val KEY_COOKIES = stringPreferencesKey("cookies_json")
        private val KEY_BUILTIN_FONT = floatPreferencesKey("speaker_builtin_font_sp")
        private val KEY_DISMISSED_UNMAPPED = stringPreferencesKey("dismissed_unmapped_ids")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_PDF_COLOR_FILTER = stringPreferencesKey("pdf_color_filter")
        private val KEY_PDF_PAGING_MODE = stringPreferencesKey("pdf_paging_mode")
        private val KEY_PDF_RENDER_QUALITY = stringPreferencesKey("pdf_render_quality")
        private val KEY_DEFAULT_HIGHLIGHT_COLOR = stringPreferencesKey("default_highlight_color")
        private val KEY_DECK_PREVIEW_MODE = stringPreferencesKey("deck_preview_mode")
        private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        private val KEY_SPEAKER_AUTO_COLLAPSE = booleanPreferencesKey("speaker_auto_collapse")
        private val KEY_DEFAULT_CACHE_ON_IMPORT = booleanPreferencesKey("default_cache_offline_on_import")
        private val KEY_NOTIFY_AGENT = booleanPreferencesKey("notify_agent_result")
        private val KEY_NOTIFY_SPEAKER = booleanPreferencesKey("notify_speaker_live")
        private val KEY_PUSH_DEVICE_ID = stringPreferencesKey("push_device_id")
        private val KEY_PUSH_FCM_TOKEN = stringPreferencesKey("push_fcm_token")
        private val KEY_NOTIF_PERMISSION_ASKED = booleanPreferencesKey("notif_permission_asked")

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val parsed = withScheme.toHttpUrlOrNull() ?: return DEFAULT_BASE_URL
            val defaultPort = if (parsed.isHttps) 443 else 80
            return if (parsed.port == defaultPort) {
                "${parsed.scheme}://${parsed.host}"
            } else {
                "${parsed.scheme}://${parsed.host}:${parsed.port}"
            }
        }

        fun originOf(baseUrl: String): String {
            val parsed = normalizeBaseUrl(baseUrl).toHttpUrlOrNull() ?: return DEFAULT_BASE_URL
            val defaultPort = if (parsed.isHttps) 443 else 80
            return if (parsed.port == defaultPort) {
                "${parsed.scheme}://${parsed.host}"
            } else {
                "${parsed.scheme}://${parsed.host}:${parsed.port}"
            }
        }
    }

    val baseUrlFlow: Flow<String> = context.dataStore.data.map { prefs ->
        normalizeBaseUrl(prefs[KEY_BASE_URL] ?: DEFAULT_BASE_URL)
    }.distinctUntilChanged()

    val usernameFlow: Flow<String?> = context.dataStore.data.map { it[KEY_USERNAME] }.distinctUntilChanged()
    val builtinFontSpFlow: Flow<Float> = context.dataStore.data.map { it[KEY_BUILTIN_FONT] ?: 19f }.distinctUntilChanged()

    private val rawAppSettingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = AppThemeMode.fromKey(prefs[KEY_THEME_MODE]),
            pdfColorFilterMode = PdfColorFilterMode.fromKey(prefs[KEY_PDF_COLOR_FILTER]),
            pdfPagingMode = PdfPagingMode.fromKey(prefs[KEY_PDF_PAGING_MODE]),
            pdfRenderQuality = PdfRenderQuality.fromKey(prefs[KEY_PDF_RENDER_QUALITY]),
            defaultHighlightColor = normalizeHighlightColor(prefs[KEY_DEFAULT_HIGHLIGHT_COLOR]),
            deckPreviewMode = DeckPreviewMode.fromKey(prefs[KEY_DECK_PREVIEW_MODE]),
            keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: true,
            speakerAutoCollapse = prefs[KEY_SPEAKER_AUTO_COLLAPSE] ?: true,
            builtinFontSp = (prefs[KEY_BUILTIN_FONT] ?: 19f).coerceIn(15f, 26f),
            defaultCacheOfflineOnImport = prefs[KEY_DEFAULT_CACHE_ON_IMPORT] ?: true,
            notifyAgentResult = prefs[KEY_NOTIFY_AGENT] ?: true,
            notifySpeakerLive = prefs[KEY_NOTIFY_SPEAKER] ?: true
        )
    }.distinctUntilChanged()

    val appSettingsState: StateFlow<AppSettings> = rawAppSettingsFlow.stateIn(
        scope = prefsScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    val appSettingsFlow: Flow<AppSettings> = appSettingsState

    suspend fun getAppSettings(): AppSettings = rawAppSettingsFlow.first()

    suspend fun loadAuthBootstrapSnapshot(): AuthBootstrapSnapshot {
        val prefs = context.dataStore.data.first()
        val rawCookies = prefs[KEY_COOKIES]
        val cookies = if (rawCookies.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<StoredCookie>>(rawCookies) }.getOrDefault(emptyList())
        }
        return AuthBootstrapSnapshot(
            baseUrl = normalizeBaseUrl(prefs[KEY_BASE_URL] ?: DEFAULT_BASE_URL),
            csrfToken = prefs[KEY_CSRF].orEmpty(),
            username = prefs[KEY_USERNAME],
            cookies = cookies
        )
    }

    suspend fun getBaseUrl(): String = baseUrlFlow.first()

    suspend fun setBaseUrl(rawUrl: String) {
        val normalized = normalizeBaseUrl(rawUrl)
        context.dataStore.edit { it[KEY_BASE_URL] = normalized }
    }

    suspend fun getCsrfToken(): String = context.dataStore.data.first()[KEY_CSRF].orEmpty()

    suspend fun setCsrfToken(token: String) {
        context.dataStore.edit { it[KEY_CSRF] = token }
    }

    suspend fun saveSessionUser(username: String?, role: String?, permissions: List<String>, csrf: String) {
        context.dataStore.edit { prefs ->
            if (username != null) prefs[KEY_USERNAME] = username else prefs.remove(KEY_USERNAME)
            if (role != null) prefs[KEY_ROLE] = role else prefs.remove(KEY_ROLE)
            prefs[KEY_PERMS] = json.encodeToString(permissions)
            if (csrf.isNotEmpty()) prefs[KEY_CSRF] = csrf
        }
    }

    suspend fun getUsername(): String? = context.dataStore.data.first()[KEY_USERNAME]
    suspend fun getRole(): String? = context.dataStore.data.first()[KEY_ROLE]
    suspend fun getPermissions(): List<String> {
        val raw = context.dataStore.data.first()[KEY_PERMS] ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun getCookies(): List<StoredCookie> {
        val raw = context.dataStore.data.first()[KEY_COOKIES] ?: return emptyList()
        return runCatching { json.decodeFromString<List<StoredCookie>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveCookies(cookies: List<StoredCookie>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_COOKIES] = json.encodeToString(cookies)
        }
    }

    suspend fun clearAuth() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_CSRF)
            prefs.remove(KEY_USERNAME)
            prefs.remove(KEY_ROLE)
            prefs.remove(KEY_PERMS)
            prefs.remove(KEY_COOKIES)
        }
    }

    suspend fun setBuiltinFontSp(sp: Float) {
        context.dataStore.edit { it[KEY_BUILTIN_FONT] = sp.coerceIn(15f, 26f) }
    }

    suspend fun getSpeakerSource(deckKey: String): String? =
        context.dataStore.data.first()[stringPreferencesKey("speaker_source:$deckKey")]

    suspend fun setSpeakerSource(deckKey: String, sourceId: String) {
        context.dataStore.edit { it[stringPreferencesKey("speaker_source:$deckKey")] = sourceId }
    }

    suspend fun getSpeakerReadingMode(deckKey: String, sourceId: String): Boolean =
        context.dataStore.data.first()[booleanPreferencesKey("speaker_mode:$deckKey:$sourceId")] ?: false

    suspend fun setSpeakerReadingMode(deckKey: String, sourceId: String, independent: Boolean) {
        context.dataStore.edit { it[booleanPreferencesKey("speaker_mode:$deckKey:$sourceId")] = independent }
    }

    suspend fun getDismissedUnmappedIds(): Set<String> {
        val raw = context.dataStore.data.first()[KEY_DISMISSED_UNMAPPED] ?: return emptySet()
        return runCatching { json.decodeFromString<Set<String>>(raw) }.getOrDefault(emptySet())
    }

    suspend fun addDismissedUnmappedId(id: String) {
        val current = getDismissedUnmappedIds() + id
        context.dataStore.edit { it[KEY_DISMISSED_UNMAPPED] = json.encodeToString(current) }
    }

    suspend fun clearDismissedUnmappedIds() {
        context.dataStore.edit { it.remove(KEY_DISMISSED_UNMAPPED) }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode.key }
    }

    suspend fun setPdfColorFilterMode(mode: PdfColorFilterMode) {
        context.dataStore.edit { it[KEY_PDF_COLOR_FILTER] = mode.key }
    }

    suspend fun setPdfPagingMode(mode: PdfPagingMode) {
        context.dataStore.edit { it[KEY_PDF_PAGING_MODE] = mode.key }
    }

    suspend fun setPdfRenderQuality(quality: PdfRenderQuality) {
        context.dataStore.edit { it[KEY_PDF_RENDER_QUALITY] = quality.key }
    }

    suspend fun setDefaultHighlightColor(color: String) {
        context.dataStore.edit { it[KEY_DEFAULT_HIGHLIGHT_COLOR] = normalizeHighlightColor(color) }
    }

    suspend fun setDeckPreviewMode(mode: DeckPreviewMode) {
        context.dataStore.edit { it[KEY_DECK_PREVIEW_MODE] = mode.key }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[KEY_KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setSpeakerAutoCollapse(enabled: Boolean) {
        context.dataStore.edit { it[KEY_SPEAKER_AUTO_COLLAPSE] = enabled }
    }

    suspend fun setDefaultCacheOfflineOnImport(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DEFAULT_CACHE_ON_IMPORT] = enabled }
    }

    suspend fun setNotifyAgentResult(enabled: Boolean) {
        context.dataStore.edit { it[KEY_NOTIFY_AGENT] = enabled }
    }

    suspend fun setNotifySpeakerLive(enabled: Boolean) {
        context.dataStore.edit { it[KEY_NOTIFY_SPEAKER] = enabled }
    }

    suspend fun getExistingPushDeviceId(): String? =
        context.dataStore.data.first()[KEY_PUSH_DEVICE_ID]?.takeIf { it.isNotBlank() }

    suspend fun getOrCreatePushDeviceId(): String {
        val existing = getExistingPushDeviceId()
        if (existing != null) return existing
        val generated = UUID.randomUUID().toString()
        context.dataStore.edit { it[KEY_PUSH_DEVICE_ID] = generated }
        return generated
    }

    suspend fun getFcmToken(): String? =
        context.dataStore.data.first()[KEY_PUSH_FCM_TOKEN]?.takeIf { it.isNotBlank() }

    suspend fun setFcmToken(token: String) {
        context.dataStore.edit { it[KEY_PUSH_FCM_TOKEN] = token }
    }

    suspend fun hasAskedNotificationPermission(): Boolean =
        context.dataStore.data.first()[KEY_NOTIF_PERMISSION_ASKED] ?: false

    suspend fun markNotificationPermissionAsked() {
        context.dataStore.edit { it[KEY_NOTIF_PERMISSION_ASKED] = true }
    }
}
