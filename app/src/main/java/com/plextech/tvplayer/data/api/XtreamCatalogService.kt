package com.plextech.tvplayer.data.api

import android.util.Base64
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

// -----------------------------------------------------------------------------
// Xtream Codes Catalog & Short EPG DTOs
// -----------------------------------------------------------------------------

data class XtreamCategoryDto(
    @SerializedName("category_id")
    val categoryId: String? = null,
    @SerializedName("category_name")
    val categoryName: String? = null
)

data class XtreamLiveStreamDto(
    @SerializedName("num")
    val num: String? = null,
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("stream_id")
    val streamId: String? = null,
    @SerializedName("stream_icon")
    val streamIcon: String? = null,
    @SerializedName("epg_channel_id")
    val epgChannelId: String? = null,
    @SerializedName("category_id")
    val categoryId: String? = null,
    @SerializedName("category_ids")
    val categoryIds: List<String>? = null,
    @SerializedName("tv_archive")
    val tvArchive: String? = null,
    @SerializedName("tv_archive_duration")
    val tvArchiveDuration: String? = null,
    @SerializedName("container_extension")
    val containerExtension: String? = null
)

data class XtreamVodStreamDto(
    @SerializedName("num")
    val num: String? = null,
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("stream_id")
    val streamId: String? = null,
    @SerializedName("stream_icon")
    val streamIcon: String? = null,
    @SerializedName("category_id")
    val categoryId: String? = null,
    @SerializedName("category_ids")
    val categoryIds: List<String>? = null,
    @SerializedName("container_extension")
    val containerExtension: String? = null
)

data class XtreamSeriesDto(
    @SerializedName("num")
    val num: String? = null,
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("series_id")
    val seriesId: String? = null,
    @SerializedName("cover")
    val cover: String? = null,
    @SerializedName("category_id")
    val categoryId: String? = null,
    @SerializedName("category_ids")
    val categoryIds: List<String>? = null
)

data class XtreamShortEpgResponse(
    @SerializedName("epg_listings")
    val epgListings: List<XtreamShortEpgItem>? = null
)

data class XtreamShortEpgItem(
    @SerializedName("id")
    val id: String? = null,
    @SerializedName("epg_id")
    val epgId: String? = null,
    @SerializedName("title")
    val title: String? = null,
    @SerializedName("lang")
    val lang: String? = null,
    @SerializedName("start")
    val start: String? = null,
    @SerializedName("end")
    val end: String? = null,
    @SerializedName("description")
    val description: String? = null,
    @SerializedName("channel_id")
    val channelId: String? = null,
    @SerializedName("start_timestamp")
    val startTimestamp: String? = null,
    @SerializedName("stop_timestamp")
    val stopTimestamp: String? = null
)

// -----------------------------------------------------------------------------
// Retrofit API Interface
// -----------------------------------------------------------------------------

interface XtreamCatalogApi {

    @GET
    suspend fun getCategories(
        @Url playerApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String
    ): Response<List<XtreamCategoryDto>>

    @GET
    suspend fun getLiveStreams(
        @Url playerApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = ACTION_LIVE_STREAMS
    ): Response<List<XtreamLiveStreamDto>>

    @GET
    suspend fun getVodStreams(
        @Url playerApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = ACTION_VOD_STREAMS
    ): Response<List<XtreamVodStreamDto>>

    @GET
    suspend fun getSeries(
        @Url playerApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = ACTION_SERIES
    ): Response<List<XtreamSeriesDto>>

    @GET
    suspend fun getShortEpg(
        @Url playerApiUrl: String,
        @Query("username") username: String,
        @Query("password") password: String,
        @Query("action") action: String = ACTION_SHORT_EPG,
        @Query("stream_id") streamId: String,
        @Query("limit") limit: Int = 4
    ): Response<XtreamShortEpgResponse>

    @Streaming
    @GET
    suspend fun downloadRawStream(
        @Url url: String
    ): Response<ResponseBody>

    companion object {
        const val ACTION_LIVE_CATEGORIES = "get_live_categories"
        const val ACTION_LIVE_STREAMS = "get_live_streams"
        const val ACTION_VOD_CATEGORIES = "get_vod_categories"
        const val ACTION_VOD_STREAMS = "get_vod_streams"
        const val ACTION_SERIES_CATEGORIES = "get_series_categories"
        const val ACTION_SERIES = "get_series"
        const val ACTION_SHORT_EPG = "get_short_epg"
    }
}

// -----------------------------------------------------------------------------
// Stream URL Builders (Xtream Codes & Dispatcharr Compatible)
// -----------------------------------------------------------------------------

object StreamUrlBuilder {

    fun normalizeDns(dnsUrl: String): String =
        XtreamAuthService.normalizeBaseUrl(dnsUrl)

    fun buildPlayerApiUrl(baseDns: String): String =
        "${normalizeDns(baseDns)}/player_api.php"

    fun buildXmltvUrl(baseDns: String, username: String, password: String): String =
        "${normalizeDns(baseDns)}/xmltv.php?username=$username&password=$password"

    fun buildLiveStreamUrl(
        baseDns: String,
        username: String,
        password: String,
        streamId: String,
        containerExtension: String = "ts"
    ): String {
        val ext = containerExtension.trim().trimStart('.').ifBlank { "ts" }
        return "${normalizeDns(baseDns)}/live/$username/$password/$streamId.$ext"
    }

    fun buildVodStreamUrl(
        baseDns: String,
        username: String,
        password: String,
        streamId: String,
        containerExtension: String = "mp4"
    ): String {
        val ext = containerExtension.trim().trimStart('.').ifBlank { "mp4" }
        return "${normalizeDns(baseDns)}/movie/$username/$password/$streamId.$ext"
    }

    fun buildSeriesEpisodeUrl(
        baseDns: String,
        username: String,
        password: String,
        episodeId: String,
        containerExtension: String = "mp4"
    ): String {
        val ext = containerExtension.trim().trimStart('.').ifBlank { "mp4" }
        return "${normalizeDns(baseDns)}/series/$username/$password/$episodeId.$ext"
    }
}

// -----------------------------------------------------------------------------
// Catalog & XMLTV HTTP Service
// -----------------------------------------------------------------------------

class XtreamCatalogService {

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CATALOG_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
        .readTimeout(CATALOG_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
        .writeTimeout(CATALOG_WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val api: XtreamCatalogApi = Retrofit.Builder()
        .baseUrl("https://localhost/")
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(XtreamCatalogApi::class.java)

    suspend fun fetchLiveCategories(
        baseDns: String,
        username: String,
        password: String
    ): List<XtreamCategoryDto> = fetchCategories(
        baseDns, username, password, XtreamCatalogApi.ACTION_LIVE_CATEGORIES
    )

    suspend fun fetchVodCategories(
        baseDns: String,
        username: String,
        password: String
    ): List<XtreamCategoryDto> = fetchCategories(
        baseDns, username, password, XtreamCatalogApi.ACTION_VOD_CATEGORIES
    )

    suspend fun fetchSeriesCategories(
        baseDns: String,
        username: String,
        password: String
    ): List<XtreamCategoryDto> = fetchCategories(
        baseDns, username, password, XtreamCatalogApi.ACTION_SERIES_CATEGORIES
    )

    private suspend fun fetchCategories(
        baseDns: String,
        username: String,
        password: String,
        action: String
    ): List<XtreamCategoryDto> = withContext(Dispatchers.IO) {
        val response = api.getCategories(
            playerApiUrl = StreamUrlBuilder.buildPlayerApiUrl(baseDns),
            username = username,
            password = password,
            action = action
        )
        if (!response.isSuccessful) {
            error("Category fetch ($action) failed: HTTP ${response.code()}")
        }
        response.body().orEmpty()
    }

    suspend fun fetchLiveStreams(
        baseDns: String,
        username: String,
        password: String
    ): List<XtreamLiveStreamDto> = withContext(Dispatchers.IO) {
        val response = api.getLiveStreams(
            playerApiUrl = StreamUrlBuilder.buildPlayerApiUrl(baseDns),
            username = username,
            password = password
        )
        if (!response.isSuccessful) {
            error("Live streams fetch failed: HTTP ${response.code()}")
        }
        response.body().orEmpty()
    }

    suspend fun fetchVodStreams(
        baseDns: String,
        username: String,
        password: String
    ): List<XtreamVodStreamDto> = withContext(Dispatchers.IO) {
        val response = api.getVodStreams(
            playerApiUrl = StreamUrlBuilder.buildPlayerApiUrl(baseDns),
            username = username,
            password = password
        )
        if (!response.isSuccessful) {
            error("VOD streams fetch failed: HTTP ${response.code()}")
        }
        response.body().orEmpty()
    }

    suspend fun fetchSeries(
        baseDns: String,
        username: String,
        password: String
    ): List<XtreamSeriesDto> = withContext(Dispatchers.IO) {
        val response = api.getSeries(
            playerApiUrl = StreamUrlBuilder.buildPlayerApiUrl(baseDns),
            username = username,
            password = password
        )
        if (!response.isSuccessful) {
            error("Series fetch failed: HTTP ${response.code()}")
        }
        response.body().orEmpty()
    }

    suspend fun fetchShortEpg(
        baseDns: String,
        username: String,
        password: String,
        streamId: String,
        limit: Int = 4
    ): List<XtreamShortEpgItem> = withContext(Dispatchers.IO) {
        val response = api.getShortEpg(
            playerApiUrl = StreamUrlBuilder.buildPlayerApiUrl(baseDns),
            username = username,
            password = password,
            streamId = streamId,
            limit = limit
        )
        if (!response.isSuccessful) return@withContext emptyList()
        response.body()?.epgListings.orEmpty()
    }

    suspend fun openRawStream(url: String): ResponseBody = withContext(Dispatchers.IO) {
        val response = api.downloadRawStream(url)
        if (!response.isSuccessful) {
            error("Stream download failed ($url): HTTP ${response.code()}")
        }
        response.body() ?: error("Empty response body from $url")
    }

    companion object {
        private const val CATALOG_CONNECT_TIMEOUT_SEC = 10L
        private const val CATALOG_READ_TIMEOUT_SEC = 45L
        private const val CATALOG_WRITE_TIMEOUT_SEC = 10L

        private val BASE64_REGEX = Regex("^[A-Za-z0-9+/=\\r\\n]+$")

        /**
         * Xtream `get_short_epg` commonly returns Base64-encoded titles and descriptions.
         * Decodes safely when valid Base64 UTF-8 is detected, otherwise returns raw text.
         */
        fun decodeXtreamText(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return ""
            if (trimmed.length >= 4 && trimmed.length % 4 == 0 && BASE64_REGEX.matches(trimmed)) {
                val decoded = runCatching {
                    String(Base64.decode(trimmed, Base64.DEFAULT), Charsets.UTF_8)
                }.getOrNull()
                if (!decoded.isNullOrBlank() && decoded.none { it.isISOControl() && it != '\n' && it != '\r' && it != '\t' }) {
                    return decoded.trim()
                }
            }
            return trimmed
        }
    }
}
