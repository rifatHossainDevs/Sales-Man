
package com.wevx.dealershipmanagement.core.network

import android.util.Log
import com.wevx.dealershipmanagement.utils.Constants
import com.wevx.dealershipmanagement.utils.TokenManager
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthInterceptor @Inject constructor(
    private val tokenManager: TokenManager
) : Interceptor {

    private val refreshLock = Any()

    private val refreshClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val path = originalRequest.url.encodedPath

        // Do not attach or refresh tokens on public auth endpoints
        val isAuthEndpoint = path.endsWith("users/login") ||
            path.endsWith("users/register") ||
            path.endsWith("users/refresh-token")

        val accessToken = tokenManager.getAccessToken()
        val requestBuilder = originalRequest.newBuilder()

        if (!isAuthEndpoint && !accessToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", formatBearer(accessToken))
        }

        val initialResponse = chain.proceed(requestBuilder.build())

        if (!isAuthEndpoint && initialResponse.code == 401) {
            synchronized(refreshLock) {
                val latestAccess = tokenManager.getAccessToken()
                // If another thread already refreshed the token, retry immediately with the new token
                if (!latestAccess.isNullOrBlank() && latestAccess != accessToken) {
                    initialResponse.close()
                    val retryReq = originalRequest.newBuilder()
                        .header("Authorization", formatBearer(latestAccess))
                        .build()
                    return chain.proceed(retryReq)
                }

                val refreshedAccess = tryRefreshAccessToken()
                if (!refreshedAccess.isNullOrBlank()) {
                    initialResponse.close()
                    val retryReq = originalRequest.newBuilder()
                        .header("Authorization", formatBearer(refreshedAccess))
                        .build()
                    return chain.proceed(retryReq)
                }
            }
        }

        return initialResponse
    }

    private fun formatBearer(token: String): String {
        return if (token.startsWith("Bearer ")) token else "Bearer $token"
    }

    private fun tryRefreshAccessToken(): String? {
        val refreshToken = tokenManager.getRefreshToken()
        if (refreshToken.isNullOrBlank()) return null

        return try {
            val payload = JSONObject().put("refreshToken", refreshToken).toString()
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("${Constants.BASE_URL}users/refresh-token")
                .post(body)
                .build()

            refreshClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) {
                    Log.w("AuthInterceptor", "Token refresh failed with HTTP ${res.code}")
                    return null
                }
                val rawBody = res.body?.string() ?: return null
                val json = JSONObject(rawBody)
                val dataObj = json.optJSONObject("data") ?: return null
                val newAccess = dataObj.optString("accessToken", "")
                val newRefresh = dataObj.optString("refreshToken", refreshToken)

                if (newAccess.isNotBlank()) {
                    tokenManager.saveToken(newAccess, newRefresh.ifBlank { refreshToken })
                    Log.d("AuthInterceptor", "Successfully refreshed access token in background")
                    newAccess
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("AuthInterceptor", "Error refreshing token", e)
            null
        }
    }
}
