package com.henriquesebastiao.downtify.core.network

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException

object HttpErrors {
    fun detail(error: HttpException): String? = runCatching {
        val body = error.response()?.errorBody()?.string()?.trim().orEmpty()
        if (body.isEmpty()) return@runCatching null

        val json = runCatching { NetworkJson.parseToJsonElement(body) }.getOrNull()
        val detail = (json as? JsonObject)?.get("detail")
        val parsed = when (detail) {
            is JsonPrimitive ->
                detail.content.takeIf { it.isNotBlank() && it != "null" }
            is JsonObject -> {
                text(detail["message"])
                    ?: text(detail["detail"])
                    ?: text(detail["error"])
            }
            else -> null
        }
        parsed ?: text((json as? JsonObject)?.get("message"))
            ?: body.takeIf { it.startsWith("{").not() && it.startsWith("[").not() }
    }.getOrNull()

    private fun text(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() && it != "null" }
}

/** The HTTP status of a failed call, or null for a network failure. */
val Throwable.httpStatus: Int? get() = (this as? HttpException)?.code()

/** `Retry-After` in seconds from a failed call, when the server sent one. */
val Throwable.retryAfterSeconds: Long? get() =
    (this as? HttpException)?.response()?.headers()?.get("Retry-After")?.trim()?.toLongOrNull()
