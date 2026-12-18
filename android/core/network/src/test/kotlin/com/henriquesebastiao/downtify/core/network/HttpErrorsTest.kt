package com.henriquesebastiao.downtify.core.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class HttpErrorsTest {
    @Test
    fun `reads string detail`() {
        val error = httpError("""{"detail":"Invite already exists"}""")

        assertEquals("Invite already exists", HttpErrors.detail(error))
    }

    @Test
    fun `reads nested detail message`() {
        val error = httpError("""{"detail":{"message":"Recipient is unavailable"}}""")

        assertEquals("Recipient is unavailable", HttpErrors.detail(error))
    }

    @Test
    fun `returns plain text detail`() {
        val error = httpError("Upload rejected", "text/plain")

        assertEquals("Upload rejected", HttpErrors.detail(error))
    }

    @Test
    fun `ignores empty body`() {
        val error = httpError("")

        assertNull(HttpErrors.detail(error))
    }

    private fun httpError(body: String, contentType: String = "application/json"): HttpException {
        val responseBody = body.toResponseBody(contentType.toMediaType())
        return HttpException(Response.error<Any>(400, responseBody))
    }
}
