package com.plextech.tvplayer.data.api

import com.plextech.tvplayer.config.BrandConfig
import com.plextech.tvplayer.data.model.DnsAttemptLog
import com.plextech.tvplayer.data.model.DnsSessionStatus
import com.plextech.tvplayer.data.model.XtreamAuthResponse
import com.plextech.tvplayer.data.model.XtreamLoginResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface XtreamPlayerApi {
    @GET
    suspend fun authenticate(
        @Url playerApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String
    ): Response<XtreamAuthResponse>
}

/**
 * Xtream Codes authentication & Multi-DNS Failover engine.
 *
 * When logging in without a custom DNS override, iterates through all configured
 * [BrandConfig.DNS_SERVERS] sequentially with a fast timeout until one responds
 * with `user_info.auth == 1`, then caches that working DNS for the active session.
 */
class XtreamAuthService {

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(FAST_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(FAST_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .writeTimeout(FAST_WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val api: XtreamPlayerApi = Retrofit.Builder()
        .baseUrl("https://localhost/")
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(XtreamPlayerApi::class.java)

    private val _activeWorkingDns = MutableStateFlow<String?>(null)
    val activeWorkingDns: StateFlow<String?> = _activeWorkingDns.asStateFlow()

    private val _dnsSessionStatus = MutableStateFlow<DnsSessionStatus>(DnsSessionStatus.Idle)
    val dnsSessionStatus: StateFlow<DnsSessionStatus> = _dnsSessionStatus.asStateFlow()

    suspend fun authenticateWithFailover(
        username: String,
        password: String,
        customDnsUrl: String = ""
    ): XtreamLoginResult = withContext(Dispatchers.IO) {
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) {
            val msg = "Username and password cannot be empty."
            _dnsSessionStatus.value = DnsSessionStatus.Failed(msg)
            return@withContext XtreamLoginResult.Failure(msg, emptyList())
        }

        val isCustomOverride = customDnsUrl.isNotBlank()
        val candidates = if (isCustomOverride) {
            listOf(normalizeBaseUrl(customDnsUrl))
        } else {
            BrandConfig.getEffectiveDnsServers()
                .map(::normalizeBaseUrl)
                .filter { it.isNotBlank() }
                .distinct()
        }

        if (candidates.isEmpty()) {
            val msg = "No DNS servers configured in BrandConfig."
            _dnsSessionStatus.value = DnsSessionStatus.Failed(msg)
            return@withContext XtreamLoginResult.Failure(msg, emptyList())
        }

        val attempts = mutableListOf<DnsAttemptLog>()

        for ((index, baseDns) in candidates.withIndex()) {
            _dnsSessionStatus.value = DnsSessionStatus.Probing(
                currentDns = baseDns,
                index = index + 1,
                total = candidates.size
            )

            val endpoint = "$baseDns/player_api.php"
            val attemptResult = runCatching {
                api.authenticate(
                    playerApiUrl = endpoint,
                    username = cleanUser,
                    password = cleanPass
                )
            }

            attemptResult.fold(
                onSuccess = { response ->
                    val body = response.body()
                    val userInfo = body?.userInfo
                    if (response.isSuccessful && userInfo?.auth == 1) {
                        attempts += DnsAttemptLog(
                            dnsUrl = baseDns,
                            success = true,
                            detail = "Authenticated (${userInfo.status ?: "Active"})"
                        )
                        _activeWorkingDns.value = baseDns
                        _dnsSessionStatus.value = DnsSessionStatus.Connected(
                            activeDns = baseDns,
                            isCustomOverride = isCustomOverride
                        )
                        return@withContext XtreamLoginResult.Success(
                            workingDnsUrl = baseDns,
                            authResponse = body,
                            attempts = attempts
                        )
                    } else {
                        val reason = when {
                            !response.isSuccessful -> "HTTP ${response.code()}"
                            userInfo == null -> "Invalid Xtream response"
                            else -> userInfo.message ?: "Auth rejected (auth=${userInfo.auth})"
                        }
                        attempts += DnsAttemptLog(baseDns, success = false, detail = reason)
                    }
                },
                onFailure = { error ->
                    val reason = error.localizedMessage ?: error::class.java.simpleName
                    attempts += DnsAttemptLog(baseDns, success = false, detail = reason)
                }
            )
        }

        val summary = if (isCustomOverride) {
            "Failed to authenticate on custom DNS: ${attempts.lastOrNull()?.detail ?: "Unreachable"}"
        } else {
            "All ${candidates.size} DNS servers failed (${attempts.lastOrNull()?.detail ?: "Connection error"})"
        }
        _dnsSessionStatus.value = DnsSessionStatus.Failed(summary)
        XtreamLoginResult.Failure(message = summary, attempts = attempts)
    }

    /**
     * Validates an M3U/M3U8 playlist URL and records it as the active session endpoint.
     */
    suspend fun validateM3uUrl(m3uUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = m3uUrl.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext Result.failure(
                IllegalArgumentException("M3U URL must start with http:// or https://")
            )
        }

        _dnsSessionStatus.value = DnsSessionStatus.Probing(cleanUrl, index = 1, total = 1)
        val result = runCatching {
            val request = Request.Builder().url(cleanUrl).get().build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code}")
                }
                cleanUrl
            }
        }

        result.onSuccess { url ->
            _activeWorkingDns.value = url
            _dnsSessionStatus.value = DnsSessionStatus.Connected(url, isCustomOverride = true)
        }.onFailure { err ->
            _dnsSessionStatus.value = DnsSessionStatus.Failed(err.localizedMessage ?: "M3U unreachable")
        }
        result
    }

    fun markSessionConnected(dnsOrUrl: String, isCustomOverride: Boolean = false) {
        val clean = dnsOrUrl.trim().trimEnd('/')
        if (clean.isNotBlank()) {
            _activeWorkingDns.value = clean
            _dnsSessionStatus.value = DnsSessionStatus.Connected(clean, isCustomOverride)
        }
    }

    fun resetStatus() {
        _dnsSessionStatus.value = DnsSessionStatus.Idle
    }

    companion object {
        private const val FAST_CONNECT_TIMEOUT_SEC = 5L
        private const val FAST_READ_TIMEOUT_SEC = 6L
        private const val FAST_WRITE_TIMEOUT_SEC = 5L

        fun normalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "http://$trimmed"
            }
        }
    }
}
