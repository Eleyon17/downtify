package com.henriquesebastiao.downtify.core.network.session

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.henriquesebastiao.downtify.core.network.NetworkJson
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer

/**
 * The paired server and its token, plus remembered signed-in profiles for 1-tap quick switching,
 * kept across launches. All device tokens are encrypted with a Keystore-backed key ([TokenCipher]).
 *
 * Reads block on first use (Keystore); call [ensureLoaded] off the main thread
 * before relying on [session].
 */
@Singleton
class SessionStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val cipher = TokenCipher(context)
    private val state = MutableStateFlow<Session?>(null)
    private val savedState = MutableStateFlow<List<Session>>(emptyList())
    private val reason = MutableStateFlow<SignOutReason?>(null)
    private val lock = Any()

    @Volatile
    private var loaded = false

    /** The active paired session, or null. */
    val session: StateFlow<Session?>
        get() {
            ensureLoaded()
            return state.asStateFlow()
        }

    /** All remembered signed-in profiles on this device, active profile first. */
    val savedSessions: StateFlow<List<Session>>
        get() {
            ensureLoaded()
            return savedState.asStateFlow()
        }

    /** Why the last session ended, for the connect screen; null after a fresh start. */
    val signOutReason: StateFlow<SignOutReason?> = reason.asStateFlow()

    val current: Session? get() = session.value

    fun ensureLoaded() {
        if (loaded) return
        synchronized(lock) {
            if (!loaded) {
                val active = readActive()
                val remembered = readSavedList().toMutableList()
                if (active != null) {
                    val idx = remembered.indexOfFirst {
                        it.profileKey == active.profileKey || it.token == active.token
                    }
                    if (idx >= 0) {
                        remembered.removeAt(idx)
                    }
                    remembered.add(0, active)
                    writeSavedList(remembered.take(MAX_SAVED_PROFILES))
                }
                savedState.value = remembered.take(MAX_SAVED_PROFILES)
                state.value = active
                loaded = true
            }
        }
    }

    fun save(session: Session) = synchronized(lock) {
        ensureLoaded()
        val updatedList = buildList {
            add(session)
            savedState.value.forEach { existing ->
                val sameAccount = existing.profileKey == session.profileKey ||
                    existing.token == session.token ||
                    (
                        session.username.isNotBlank() &&
                            existing.serverId == session.serverId &&
                            existing.username.equals(session.username, ignoreCase = true)
                        )
                if (!sameAccount && size < MAX_SAVED_PROFILES) {
                    add(existing)
                }
            }
        }
        writeActive(session)
        writeSavedList(updatedList)
        loaded = true
        reason.value = null
        savedState.value = updatedList
        state.value = session
    }

    /** Updates what the server or user profile calls itself, keeping the token. */
    fun update(transform: (Session) -> Session) = synchronized(lock) {
        ensureLoaded()
        val current = state.value ?: return@synchronized
        save(transform(current))
    }

    /** Switches the active profile to [profileKey] if remembered on this device. */
    fun switchTo(profileKey: String): Session? = synchronized(lock) {
        ensureLoaded()
        val target = savedState.value.firstOrNull { it.profileKey == profileKey } ?: return@synchronized null
        val reordered = listOf(target) + savedState.value.filterNot { it.profileKey == profileKey }
        writeActive(target)
        writeSavedList(reordered)
        reason.value = null
        savedState.value = reordered
        state.value = target
        target
    }

    /** Removes one remembered profile; switches to the next profile if the active one was removed. */
    fun removeProfile(profileKey: String): Session? = synchronized(lock) {
        ensureLoaded()
        val currentActive = state.value
        val remaining = savedState.value.filterNot { it.profileKey == profileKey }
        writeSavedList(remaining)
        savedState.value = remaining
        if (currentActive != null && currentActive.profileKey != profileKey) {
            return@synchronized currentActive
        }
        val next = remaining.firstOrNull()
        if (next != null) {
            writeActive(next)
            reason.value = null
            state.value = next
        } else {
            clearActivePrefs()
            reason.value = SignOutReason.User
            state.value = null
        }
        next
    }

    /** Signs out the active profile while keeping any other remembered profiles available. */
    fun clear(why: SignOutReason) = synchronized(lock) {
        ensureLoaded()
        val activeToken = state.value?.token
        val activeKey = state.value?.profileKey
        val remaining = savedState.value.filterNot {
            (activeToken != null && it.token == activeToken) ||
                (activeKey != null && it.profileKey == activeKey)
        }
        clearActivePrefs()
        writeSavedList(remaining)
        loaded = true
        savedState.value = remaining
        reason.value = why
        state.value = null
    }

    /**
     * The server refused [token] (401 "Invalid or revoked token", or WebSocket
     * 4401). Drops it — unless the session changed meanwhile (a new pairing).
     */
    fun onRevoked(token: String) = synchronized(lock) {
        ensureLoaded()
        if (state.value?.token == token) {
            Log.w(TAG, "The server refused this phone's token: unpaired")
            clear(SignOutReason.Revoked)
        } else {
            val remaining = savedState.value.filterNot { it.token == token }
            if (remaining.size != savedState.value.size) {
                writeSavedList(remaining)
                savedState.value = remaining
            }
        }
    }

    private fun writeActive(session: Session) {
        prefs.edit {
            putString(KEY_BASE_URL, session.baseUrl)
            putString(KEY_SERVER_ID, session.serverId)
            putString(KEY_SERVER_NAME, session.serverName)
            putString(KEY_DEVICE_ID, session.deviceId)
            putString(KEY_USERNAME, session.username)
            putInt(KEY_USER_ID, session.userId)
            putString(KEY_DISPLAY_NAME, session.displayName)
            putBoolean(KEY_HAS_AVATAR, session.hasAvatar)
            putString(KEY_AVATAR_VERSION, session.avatarVersion)
            putString(KEY_TOKEN, cipher.encrypt(session.token))
        }
    }

    private fun clearActivePrefs() {
        prefs.edit {
            remove(KEY_BASE_URL)
            remove(KEY_SERVER_ID)
            remove(KEY_SERVER_NAME)
            remove(KEY_DEVICE_ID)
            remove(KEY_USERNAME)
            remove(KEY_USER_ID)
            remove(KEY_DISPLAY_NAME)
            remove(KEY_HAS_AVATAR)
            remove(KEY_AVATAR_VERSION)
            remove(KEY_TOKEN)
        }
    }

    private fun writeSavedList(list: List<Session>) {
        prefs.edit {
            if (list.isEmpty()) {
                remove(KEY_SAVED_SESSIONS)
            } else {
                val json = NetworkJson.encodeToString(ListSerializer(Session.serializer()), list)
                putString(KEY_SAVED_SESSIONS, cipher.encrypt(json))
            }
        }
    }

    private fun readSavedList(): List<Session> {
        val encrypted = prefs.getString(KEY_SAVED_SESSIONS, null) ?: return emptyList()
        return try {
            val raw = cipher.decrypt(encrypted)
            NetworkJson.decodeFromString(ListSerializer(Session.serializer()), raw)
        } catch (e: Exception) {
            Log.w(TAG, "Could not decrypt saved sessions list", e)
            prefs.edit { remove(KEY_SAVED_SESSIONS) }
            emptyList()
        }
    }

    private fun readActive(): Session? {
        val baseUrl = prefs.getString(KEY_BASE_URL, null) ?: return null
        val encrypted = prefs.getString(KEY_TOKEN, null) ?: return null
        val token = try {
            cipher.decrypt(encrypted)
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Could not decrypt the device token; pairing again", e)
            prefs.edit { clear() }
            return null
        }
        return Session(
            baseUrl = baseUrl,
            serverId = prefs.getString(KEY_SERVER_ID, "").orEmpty(),
            serverName = prefs.getString(KEY_SERVER_NAME, "").orEmpty(),
            deviceId = prefs.getString(KEY_DEVICE_ID, "").orEmpty(),
            token = token,
            username = prefs.getString(KEY_USERNAME, "").orEmpty(),
            userId = prefs.getInt(KEY_USER_ID, 0),
            displayName = prefs.getString(KEY_DISPLAY_NAME, "").orEmpty(),
            hasAvatar = prefs.getBoolean(KEY_HAS_AVATAR, false),
            avatarVersion = prefs.getString(KEY_AVATAR_VERSION, "").orEmpty(),
        )
    }

    private companion object {
        const val TAG = "SessionStore"
        const val MAX_SAVED_PROFILES = 10
        const val PREFS = "downtify_session"
        const val KEY_BASE_URL = "base_url"
        const val KEY_SERVER_ID = "server_id"
        const val KEY_SERVER_NAME = "server_name"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_TOKEN = "token"
        const val KEY_USERNAME = "username"
        const val KEY_USER_ID = "user_id"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_HAS_AVATAR = "has_avatar"
        const val KEY_AVATAR_VERSION = "avatar_version"
        const val KEY_SAVED_SESSIONS = "saved_sessions_enc"
    }
}
