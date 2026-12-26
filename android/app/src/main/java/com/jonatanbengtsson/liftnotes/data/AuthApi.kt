package com.jonatanbengtsson.liftnotes.data

import org.json.JSONObject

sealed interface LoginResult {
    data class Success(val sessionId: String, val userId: Int) : LoginResult
    data object InvalidCredentials : LoginResult
    data object NetworkError : LoginResult
    data object ServerError : LoginResult
}

interface AuthApi {
    suspend fun login(username: String, password: String): LoginResult
}

class HttpAuthApi(private val client: ApiClient) : AuthApi {

    override suspend fun login(username: String, password: String): LoginResult {
        val body = JSONObject()
            .put("username", username)
            .put("password", password)

        val result = client.sendWithoutSession("POST", "/login", body) {
            LoginResult.Success(sessionId = it.getString("session_id"), userId = it.getInt("user_id"))
        }
        return when (result) {
            is ApiResult.Success -> result.value
            ApiResult.Unauthorized -> LoginResult.InvalidCredentials
            ApiResult.NetworkError -> LoginResult.NetworkError
            ApiResult.ServerError, is ApiResult.Rejected -> LoginResult.ServerError
        }
    }
}
