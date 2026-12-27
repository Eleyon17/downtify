package com.henriquesebastiao.downtify.core.network.session

import java.util.Locale
import kotlinx.serialization.Serializable

/** The server this phone is paired with, and its device token. */
@Serializable
data class Session(
    /** No trailing slash; may have a path (a reverse proxy). */
    val baseUrl: String,
    val serverId: String,
    val serverName: String,
    val deviceId: String,
    val token: String,
    /** The account the device belongs to; blank on servers without accounts. */
    val username: String = "",
    val userId: Int = 0,
    val displayName: String = "",
    val hasAvatar: Boolean = false,
    val avatarVersion: String = "",
) {
    val profileKey: String
        get() {
            val srv = serverId.ifBlank { baseUrl.trimEnd('/').lowercase(Locale.ROOT) }
            val acct = when {
                userId > 0 -> "u$userId"
                username.isNotBlank() -> "n:${username.trim().lowercase(Locale.ROOT)}"
                else -> "d:$deviceId"
            }
            return "$srv|$acct"
        }

    val displayLabel: String
        get() = displayName.trim().ifBlank {
            username.trim().ifBlank {
                serverName.trim().ifBlank { baseUrl }
            }
        }

    val initial: String
        get() = (displayLabel.firstOrNull { !it.isWhitespace() } ?: '?')
            .uppercaseChar()
            .toString()

    override fun toString(): String =
        "Session(baseUrl=$baseUrl, serverId=$serverId, deviceId=$deviceId, user=$username, token=***)"
}

/** Whose cached audio this is: one server and one pairing (the read-ahead cache and its receipts). */
val Session.cacheOwner: String get() = "${serverId.ifBlank { baseUrl }}\u0000$deviceId"

/** Why the app is back at the connect screen. */
enum class SignOutReason {
    /** The user unpaired or changed server. */
    User,

    /** The server answered 401 to our token, or closed the socket with 4401. */
    Revoked,
}
