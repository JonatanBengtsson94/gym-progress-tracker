package com.jonatanbengtsson.liftnotes.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>

    sealed interface Failure : ApiResult<Nothing>

    /**
     * The server answered 401: the session has ended, or for a login, the credentials are wrong. Also
     * returned without sending anything when there's no session.
     */
    data object Unauthorized : Failure
    data object NetworkError : Failure

    /** The server refused the request with a 4xx [status] other than 401, so sending it again unchanged won't help. */
    data class Rejected(val status: Int) : Failure
    data object ServerError : Failure
}

/** Sends requests to the backend, as the logged-in user unless said otherwise. */
class ApiClient(private val baseUrl: String, private val sessionRepository: SessionRepository) {

    /**
     * Sends a request as the logged-in user and hands a successful response's body to [parse], as an
     * empty object if there is none. A 401 ends the session the request was sent with, which logs the
     * user out unless they've logged in again since. Waits for the saved session to be read from disk,
     * and sends nothing if there is none.
     */
    suspend fun <T> send(method: String, path: String, body: JSONObject? = null, parse: (JSONObject) -> T): ApiResult<T> =
        sendWithSession(method, { path }, body, parse)

    /** Gets [path], which is given the logged-in user's id, as [send] does. */
    suspend fun <T> getOwn(path: (userId: Int) -> String, parse: (JSONObject) -> T): ApiResult<T> =
        sendWithSession("GET", path, body = null, parse)

    private suspend fun <T> sendWithSession(
        method: String,
        path: (userId: Int) -> String,
        body: JSONObject?,
        parse: (JSONObject) -> T
    ): ApiResult<T> {
        val session = sessionRepository.session.first { it != SessionState.Loading } as? SessionState.LoggedIn
            ?: return ApiResult.Unauthorized
        val result = exchange(method, path(session.userId), body, session.sessionId, parse)
        if (result == ApiResult.Unauthorized) sessionRepository.endSession(session.sessionId)
        return result
    }

    /** Sends a request without a session, for logging in. */
    suspend fun <T> sendWithoutSession(method: String, path: String, body: JSONObject? = null, parse: (JSONObject) -> T): ApiResult<T> =
        exchange(method, path, body, sessionId = null, parse)

    private suspend fun <T> exchange(
        method: String,
        path: String,
        body: JSONObject?,
        sessionId: String?,
        parse: (JSONObject) -> T
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        val connection = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (sessionId != null) connection.setRequestProperty("Authorization", "Bearer $sessionId")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }

            when (connection.responseCode) {
                in 200..299 -> {
                    val response = connection.inputStream.bufferedReader().use { it.readText() }
                    ApiResult.Success(parse(if (response.isEmpty()) JSONObject() else JSONObject(response)))
                }
                HttpURLConnection.HTTP_UNAUTHORIZED -> ApiResult.Unauthorized
                in 400..499 -> ApiResult.Rejected(connection.responseCode)
                else -> ApiResult.ServerError
            }
        } catch (e: IOException) {
            Log.w(TAG, "$method $path to $baseUrl failed", e)
            ApiResult.NetworkError
        } catch (e: JSONException) {
            Log.w(TAG, "Unexpected response to $method $path", e)
            ApiResult.ServerError
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Unexpected value in response to $method $path", e)
            ApiResult.ServerError
        } catch (e: DateTimeException) {
            Log.w(TAG, "Unexpected timestamp in response to $method $path", e)
            ApiResult.ServerError
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "ApiClient"
        const val TIMEOUT_MS = 10_000
    }
}

/** The array's elements, each of which must be an object. */
fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

/** The time in [value], an RFC 3339 timestamp, which the backend may send with a UTC offset other than Z. */
fun parseTimestamp(value: String): Instant = OffsetDateTime.parse(value).toInstant()
