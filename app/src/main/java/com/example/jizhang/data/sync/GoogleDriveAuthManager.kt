package com.example.jizhang.data.sync

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class GoogleAuthRequiredException(message: String) : IOException(message)

sealed interface GoogleAuthStepResult {
    data class Authorized(val accessToken: String) : GoogleAuthStepResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : GoogleAuthStepResult
    data class Error(val message: String) : GoogleAuthStepResult
}

interface GoogleDriveTokenProvider {
    suspend fun getAccessToken(config: WebDavConfig): Result<String>
    fun updateCachedToken(accessToken: String?, accountEmail: String = "")
    fun invalidateCachedToken()
}

/**
 * 基于 Google Play Services Identity AuthorizationClient 的无密钥一键授权管理器。
 *
 * - 权限最小化：仅申请 `drive.file`（只访问本 App 在 Google 云盘创建的目录与文件）与 `userinfo.email`（用于展示已连接账号）。
 * - 无需在 APK 中硬编码任何 Client Secret；通过包名 + 签名 SHA-1 由 Google Play Services 安全校验。
 */
class GoogleDriveAuthManager(
    private val appContext: Context
) : GoogleDriveTokenProvider {

    companion object {
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val SCOPE_USER_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
        private const val CACHE_TTL_MS = 40 * 60 * 1000L
    }

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedEmail: String = ""

    @Volatile
    private var cachedAtMs: Long = 0L

    fun isPlayServicesAvailable(): Boolean {
        return runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS
        }.getOrDefault(false)
    }

    private fun buildRequest(accountEmail: String? = null): AuthorizationRequest {
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_DRIVE_FILE), Scope(SCOPE_USER_EMAIL)))
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail.trim(), "com.google"))
        }
        return builder.build()
    }

    /**
     * 交互式发起 Google Drive 授权（在云同步设置页点击「连接 Google 账号」时调用）。
     */
    suspend fun requestInteractiveAuthorization(activity: Activity): GoogleAuthStepResult {
        if (!isPlayServicesAvailable()) {
            return GoogleAuthStepResult.Error("当前设备未启用 Google Play 服务，请先在系统设置中开启 Google 服务框架")
        }
        return try {
            val result = Identity.getAuthorizationClient(activity)
                .authorize(buildRequest(accountEmail = null))
                .awaitResult()
            when {
                result.hasResolution() && result.pendingIntent != null -> {
                    GoogleAuthStepResult.NeedsConsent(result.pendingIntent!!)
                }
                !result.accessToken.isNullOrBlank() -> {
                    val token = result.accessToken!!
                    updateCachedToken(token)
                    GoogleAuthStepResult.Authorized(token)
                }
                else -> GoogleAuthStepResult.Error("未能获取 Google 授权令牌，请重试")
            }
        } catch (e: Exception) {
            GoogleAuthStepResult.Error(formatAuthError(e))
        }
    }

    /**
     * 处理系统授权弹窗返回结果。
     */
    fun handleAuthorizationIntentResult(activity: Activity, data: Intent?): GoogleAuthStepResult {
        if (data == null) {
            return GoogleAuthStepResult.Error("已取消 Google 账号授权")
        }
        return try {
            val result: AuthorizationResult = Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                updateCachedToken(token)
                GoogleAuthStepResult.Authorized(token)
            } else {
                GoogleAuthStepResult.Error("Google 授权未返回有效令牌，请重试")
            }
        } catch (e: Exception) {
            GoogleAuthStepResult.Error(formatAuthError(e))
        }
    }

    /**
     * 静默获取 / 续期 Access Token（供同步与后台自动同步使用）。
     */
    override suspend fun getAccessToken(config: WebDavConfig): Result<String> {
        if (!config.googleAuthorized) {
            return Result.failure(GoogleAuthRequiredException("请先在云同步页连接 Google 账号"))
        }

        val now = System.currentTimeMillis()
        val existing = cachedToken
        val targetEmail = config.googleAccountEmail.trim().lowercase()
        val emailMatches = cachedEmail.isEmpty() || targetEmail.isEmpty() || cachedEmail == targetEmail
        if (!existing.isNullOrBlank() && emailMatches && (now - cachedAtMs) < CACHE_TTL_MS) {
            return Result.success(existing)
        }

        if (!isPlayServicesAvailable()) {
            return Result.failure(IOException("当前设备未启用 Google Play 服务，无法连接 Google 云盘"))
        }

        return runCatching {
            val result = Identity.getAuthorizationClient(appContext)
                .authorize(buildRequest(accountEmail = config.googleAccountEmail.ifBlank { null }))
                .awaitResult()
            if (result.hasResolution()) {
                invalidateCachedToken()
                throw GoogleAuthRequiredException("Google 云盘授权已过期，请重新点击「连接 Google 账号」")
            }
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                invalidateCachedToken()
                throw GoogleAuthRequiredException("无法刷新 Google 授权令牌，请重新连接 Google 账号")
            }
            updateCachedToken(token, config.googleAccountEmail)
            token
        }.recoverCatching { err ->
            if (err is GoogleAuthRequiredException) throw err
            throw IOException(formatAuthError(err), err)
        }
    }

    override fun updateCachedToken(accessToken: String?, accountEmail: String) {
        cachedToken = accessToken
        cachedEmail = accountEmail.trim().lowercase()
        cachedAtMs = if (accessToken.isNullOrBlank()) 0L else System.currentTimeMillis()
    }

    override fun invalidateCachedToken() {
        cachedToken = null
        cachedAtMs = 0L
    }

    private fun formatAuthError(error: Throwable): String {
        if (error is ApiException) {
            return when (error.statusCode) {
                CommonStatusCodes.CANCELED -> "已取消 Google 账号授权"
                CommonStatusCodes.NETWORK_ERROR -> "网络异常，请确认当前网络可访问 Google 服务"
                CommonStatusCodes.DEVELOPER_ERROR ->
                    "Google OAuth 凭据未匹配 (错误码 10)：请确认已在 Google Cloud 创建 Android OAuth 客户端并配置包名与 SHA-1"
                CommonStatusCodes.SIGN_IN_REQUIRED ->
                    "请先在手机系统中登录 Google 账号"
                else -> "Google 授权失败 (错误码 ${error.statusCode})：${error.message ?: "请检查网络与 Google Cloud 配置"}"
            }
        }
        return error.message ?: "Google 授权失败，请重试"
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
