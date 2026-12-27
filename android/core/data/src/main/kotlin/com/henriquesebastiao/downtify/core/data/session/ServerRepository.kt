package com.henriquesebastiao.downtify.core.data.session

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.henriquesebastiao.downtify.core.data.di.ApplicationScope
import com.henriquesebastiao.downtify.core.data.sync.RoomLibraryStore
import com.henriquesebastiao.downtify.core.model.ServerInfo
import com.henriquesebastiao.downtify.core.network.ApiFactory
import com.henriquesebastiao.downtify.core.network.NetworkJson
import com.henriquesebastiao.downtify.core.network.PairingClient
import com.henriquesebastiao.downtify.core.network.ServerProbe
import com.henriquesebastiao.downtify.core.network.dto.ServerInfoDto
import com.henriquesebastiao.downtify.core.network.session.Session
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import com.henriquesebastiao.downtify.core.network.session.SignOutReason
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

/** How the paired server is doing, for the Settings card and Home's status line. */
enum class ConnectionState {
    /** Not checked yet this launch. */
    Unknown,
    Connected,

    /** The address doesn't answer (off, another network): the app works from what it synced. */
    Unreachable,

    /** Another server answers at the address: its `server_id` differs from the paired one. */
    DifferentServer,
}

sealed interface AddAccountResult {
    data class Added(val session: Session) : AddAccountResult
    data object WrongPassword : AddAccountResult
    data object SignInOff : AddAccountResult
    data object InvalidAddress : AddAccountResult
    data object Unreachable : AddAccountResult
    data object NotCompatibleServer : AddAccountResult
    data class Failed(val detail: String) : AddAccountResult
}

/** The paired server: signing in or pairing, switching profiles, and offline reachability. */
@Singleton
class ServerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: SessionStore,
    private val probe: ServerProbe,
    private val pairing: PairingClient,
    private val apis: ApiFactory,
    private val library: RoomLibraryStore,
    private val prefs: DataStore<Preferences>,
    @ApplicationScope private val scope: CoroutineScope,
) {
    val session: StateFlow<Session?> get() = sessions.session
    val savedSessions: StateFlow<List<Session>> get() = sessions.savedSessions
    val signOutReason: StateFlow<SignOutReason?> get() = sessions.signOutReason

    private val connectivity = runCatching {
        context.getSystemService(ConnectivityManager::class.java)
    }.getOrNull()

    private val hasNetworkTransport = MutableStateFlow(readHasTransport())

    private val connectionState = MutableStateFlow(ConnectionState.Unknown)
    val connection: StateFlow<ConnectionState> = connectionState.asStateFlow()

    /** True whenever the device has no active network or the paired server cannot be reached. */
    val isOffline: StateFlow<Boolean> = combine(hasNetworkTransport, connectionState) { hasNet, conn ->
        !hasNet || conn == ConnectionState.Unreachable
    }.stateIn(scope, SharingStarted.Eagerly, !hasNetworkTransport.value)

    /** The server's last known `/api/server/info`, kept across launches (capabilities matter offline too). */
    val serverInfo: StateFlow<ServerInfo?> = prefs.data
        .map { p ->
            p[SERVER_INFO]?.let {
                runCatching { NetworkJson.decodeFromString<ServerInfoDto>(it).toModel() }.getOrNull()
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    init {
        runCatching {
            connectivity?.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val wasOffline = !hasNetworkTransport.value
                        hasNetworkTransport.value = true
                        if (wasOffline && sessions.current != null) {
                            scope.launch { refresh() }
                        }
                    }

                    override fun onLost(network: Network) {
                        hasNetworkTransport.value = readHasTransport()
                    }
                },
            )
        }
    }

    private fun readHasTransport(): Boolean {
        val cm = connectivity ?: return true
        return runCatching { cm.activeNetwork != null }.getOrDefault(true)
    }

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) { sessions.ensureLoaded() }

    /** Checks what the user typed or picked. */
    suspend fun probe(input: String): ServerProbe.Result = probe.probe(input)

    suspend fun check(baseUrl: String): ServerProbe.Result = probe.check(baseUrl)

    /** Signs in to the server at [baseUrl] (already checked: [info]) with the account's password. */
    suspend fun signIn(baseUrl: String, info: ServerInfo, username: String, password: String): PairingClient.Result =
        adopt(info, pairing.signIn(baseUrl, username, password, deviceName()))

    /** Registers a new user account on [baseUrl] and adopts its device token. */
    suspend fun signUp(
        baseUrl: String,
        info: ServerInfo,
        username: String,
        password: String,
        email: String = "",
        displayName: String = "",
    ): PairingClient.Result =
        adopt(info, pairing.signUp(baseUrl, username, password, email, displayName, deviceName()))

    /** Pairs with the server at [baseUrl] (already checked: [info]) with a code from its web page. */
    suspend fun pair(baseUrl: String, info: ServerInfo, code: String): PairingClient.Result =
        adopt(info, pairing.pair(baseUrl, code, deviceName()))

    /**
     * Probes [addressInput] (defaulting to current server) and signs into another
     * account without losing existing remembered profiles.
     */
    suspend fun addAccount(addressInput: String, username: String, password: String): AddAccountResult {
        val target = addressInput.trim().ifBlank { sessions.current?.baseUrl.orEmpty() }
        if (target.isBlank()) return AddAccountResult.InvalidAddress
        return when (val probed = probe.probe(target)) {
            is ServerProbe.Result.Found -> {
                when (val res = signIn(probed.baseUrl, probed.info, username.trim(), password)) {
                    is PairingClient.Result.Paired -> AddAccountResult.Added(res.session)
                    PairingClient.Result.WrongPassword -> AddAccountResult.WrongPassword
                    PairingClient.Result.SignInOff -> AddAccountResult.SignInOff
                    PairingClient.Result.Unreachable -> AddAccountResult.Unreachable
                    is PairingClient.Result.TooManyAttempts ->
                        AddAccountResult.Failed("Too many attempts (${res.retryAfterSeconds}s)")
                    is PairingClient.Result.Failed -> AddAccountResult.Failed("HTTP ${res.status}")
                    PairingClient.Result.WrongCode -> AddAccountResult.WrongPassword
                }
            }
            ServerProbe.Result.InvalidAddress -> AddAccountResult.InvalidAddress
            ServerProbe.Result.Unreachable -> AddAccountResult.Unreachable
            ServerProbe.Result.NotDowntify, is ServerProbe.Result.TooNew ->
                AddAccountResult.NotCompatibleServer
        }
    }

    /** Switches immediately to a remembered profile on this device. */
    suspend fun switchProfile(profileKey: String): Boolean {
        val prev = sessions.current
        if (prev?.profileKey == profileKey) return true
        val next = withContext(Dispatchers.IO) { sessions.switchTo(profileKey) } ?: return false
        if (prev != null && prev.serverId != next.serverId) {
            library.clearServerData()
        } else if (prev != null && prev.profileKey != next.profileKey) {
            library.clearUserData()
        }
        connectionState.value = ConnectionState.Unknown
        return true
    }

    /** Removes one remembered profile; transitions cleanly if the active profile was removed. */
    suspend fun removeProfile(profileKey: String) {
        val prev = sessions.current
        val next = withContext(Dispatchers.IO) { sessions.removeProfile(profileKey) }
        if (next == null) {
            connectionState.value = ConnectionState.Unknown
        } else if (prev != null && prev.profileKey != next.profileKey) {
            if (prev.serverId != next.serverId) {
                library.clearServerData()
            } else {
                library.clearUserData()
            }
            connectionState.value = ConnectionState.Unknown
        }
    }

    /**
     * Keeps the token a sign-in or a pairing got. Starting over with a different
     * server than the local library came from clears the library first.
     */
    private suspend fun adopt(info: ServerInfo, result: PairingClient.Result): PairingClient.Result {
        if (result is PairingClient.Result.Paired) {
            val prev = sessions.current
            val session = result.session.copy(
                serverId = result.session.serverId.ifEmpty { info.serverId },
                serverName = result.session.serverName.ifEmpty { info.name },
            )
            val previousServerId = library.syncState()?.serverId
            if (previousServerId != null && previousServerId != session.serverId) {
                library.clearServerData()
            } else if (prev != null && prev.profileKey != session.profileKey) {
                library.clearUserData()
            }
            saveInfo(info)
            withContext(Dispatchers.IO) { sessions.save(session) }
            hasNetworkTransport.value = readHasTransport()
            connectionState.value = ConnectionState.Connected
        }
        return result
    }

    /** Signs out the active profile (keeps other remembered profiles available on the connect screen). */
    suspend fun unpair() = withContext(Dispatchers.IO) {
        sessions.clear(SignOutReason.User)
        connectionState.value = ConnectionState.Unknown
    }

    /** Syncs account display name, username, and avatar metadata from `GET /api/me`. */
    private suspend fun refreshUser(baseUrl: String) {
        val user = try {
            apis.create(baseUrl).me().user ?: return
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            return
        } catch (_: HttpException) {
            return
        }
        val current = sessions.current ?: return
        if (
            user.username != current.username ||
            user.id != current.userId ||
            user.displayName != current.displayName ||
            user.hasAvatar != current.hasAvatar ||
            user.avatarVersion != current.avatarVersion
        ) {
            withContext(Dispatchers.IO) {
                sessions.update {
                    it.copy(
                        username = user.username.ifBlank { it.username },
                        userId = if (user.id > 0) user.id else it.userId,
                        displayName = user.displayName,
                        hasAvatar = user.hasAvatar,
                        avatarVersion = user.avatarVersion,
                    )
                }
            }
        }
    }

    /** Asks the paired server who it is now; updates the name, capabilities and [connection]. */
    suspend fun refresh(): ConnectionState {
        hasNetworkTransport.value = readHasTransport()
        val current = sessions.current ?: return ConnectionState.Unknown
        if (!hasNetworkTransport.value) {
            connectionState.value = ConnectionState.Unreachable
            return ConnectionState.Unreachable
        }
        val state = when (val result = probe.check(current.baseUrl)) {
            is ServerProbe.Result.Found -> {
                if (current.serverId.isNotEmpty() && result.info.serverId != current.serverId) {
                    ConnectionState.DifferentServer
                } else {
                    saveInfo(result.info)
                    if (result.info.name != current.serverName) {
                        withContext(Dispatchers.IO) { sessions.update { it.copy(serverName = result.info.name) } }
                    }
                    refreshUser(current.baseUrl)
                    ConnectionState.Connected
                }
            }

            ServerProbe.Result.NotDowntify, is ServerProbe.Result.TooNew -> ConnectionState.DifferentServer

            else -> ConnectionState.Unreachable
        }
        connectionState.value = state
        return state
    }

    /**
     * `GET /api/auth/status`: whether the server still knows this phone. Used when
     * the WebSocket is refused, which the server answers with 403 before accepting.
     * Drops the token when it doesn't.
     */
    suspend fun verifyStillPaired() {
        val current = sessions.current ?: return
        val status = try {
            apis.create(current.baseUrl).authStatus()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        if (status.via != "device") sessions.onRevoked(current.token)
    }

    fun markUnreachable() {
        hasNetworkTransport.value = readHasTransport()
        if (connectionState.value != ConnectionState.DifferentServer) {
            connectionState.value = ConnectionState.Unreachable
        }
    }

    fun markConnected() {
        hasNetworkTransport.value = true
        if (connectionState.value != ConnectionState.DifferentServer) {
            connectionState.value = ConnectionState.Connected
        }
    }

    private suspend fun saveInfo(info: ServerInfo) {
        prefs.edit {
            it[SERVER_INFO] = NetworkJson.encodeToString(ServerInfoDto.serializer(), ServerInfoDto.from(info))
        }
    }

    /** What the web page's Paired apps list shows: the name the user gave the phone, else its model. */
    private fun deviceName(): String =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() }
            ?: listOf(Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, Build.MODEL)
                .distinct()
                .joinToString(" ")

    private companion object {
        val SERVER_INFO = stringPreferencesKey("server_info")
    }
}
