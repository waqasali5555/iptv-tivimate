package com.plextech.tvplayer.util

import com.plextech.tvplayer.data.local.CatalogType
import com.plextech.tvplayer.data.local.CategoryEntity
import com.plextech.tvplayer.data.local.ChannelEntity
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import kotlin.math.absoluteValue

data class M3uParseResult(
    val categories: List<CategoryEntity>,
    val channels: List<ChannelEntity>,
    val epgUrl: String?
)

/**
 * Streaming line-by-line `#EXTM3U` playlist parser supporting `tvg-id`, `tvg-name`,
 * `tvg-logo`, `group-title`, and header `url-tvg` / `x-tvg-url` attributes.
 */
object M3uParser {

    private val ATTR_REGEX = Regex("""([a-zA-Z0-9_-]+)\s*=\s*"([^"]*)"""")

    fun parse(inputStream: InputStream, playlistSlot: Int): M3uParseResult {
        val categoriesMap = LinkedHashMap<String, CategoryEntity>()
        val channels = ArrayList<ChannelEntity>(512)
        var discoveredEpgUrl: String? = null

        var pendingExtInf: ExtInfMeta? = null
        var channelCounter = 0
        var categorySortOrder = 0

        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8), BUFFER_BYTES).use { reader ->
            var line = reader.readLine()
            while (line != null) {
                val trimmed = line.trim()
                when {
                    trimmed.isEmpty() -> Unit
                    trimmed.startsWith("#EXTM3U", ignoreCase = true) -> {
                        if (discoveredEpgUrl == null) {
                            val headerAttrs = parseAttributes(trimmed)
                            discoveredEpgUrl = headerAttrs["url-tvg"]
                                ?: headerAttrs["x-tvg-url"]
                                ?: headerAttrs["tvg-url"]
                        }
                    }
                    trimmed.startsWith("#EXTINF:", ignoreCase = true) -> {
                        pendingExtInf = parseExtInfLine(trimmed)
                    }
                    trimmed.startsWith("#") -> {
                        // Ignore other directives (#EXTGRP, #EXTVLCOPT, etc.)
                    }
                    else -> {
                        // Stream URL line
                        val meta = pendingExtInf
                        pendingExtInf = null
                        if (meta != null && isSupportedStreamUrl(trimmed)) {
                            channelCounter += 1
                            val type = detectCatalogType(trimmed)
                            val groupTitle = meta.groupTitle.ifBlank { "Uncategorized" }
                            val catId = buildCategoryKey(type, groupTitle)

                            if (!categoriesMap.containsKey(catId)) {
                                categoriesMap[catId] = CategoryEntity(
                                    id = CategoryEntity.buildId(playlistSlot, type, catId),
                                    playlistSlot = playlistSlot,
                                    categoryId = catId,
                                    categoryName = groupTitle,
                                    type = type,
                                    sortOrder = categorySortOrder++
                                )
                            }

                            val stableStreamId = "m3u_${channelCounter}_${trimmed.hashCode().absoluteValue}"
                            val ext = extractExtension(trimmed)

                            channels.add(
                                ChannelEntity(
                                    id = ChannelEntity.buildId(playlistSlot, type, stableStreamId),
                                    playlistSlot = playlistSlot,
                                    streamId = stableStreamId,
                                    name = meta.displayName.ifBlank { "Channel $channelCounter" },
                                    streamIcon = meta.tvgLogo,
                                    epgChannelId = meta.tvgId,
                                    categoryId = catId,
                                    streamUrl = trimmed,
                                    type = type,
                                    containerExtension = ext,
                                    streamNum = channelCounter
                                )
                            )
                        }
                    }
                }
                line = reader.readLine()
            }
        }

        return M3uParseResult(
            categories = categoriesMap.values.toList(),
            channels = channels,
            epgUrl = discoveredEpgUrl?.takeIf { it.isNotBlank() }
        )
    }

    private fun parseExtInfLine(line: String): ExtInfMeta {
        val commaIndex = findLastUnquotedComma(line)
        val headerPart = if (commaIndex >= 0) line.substring(0, commaIndex) else line
        val titlePart = if (commaIndex >= 0) line.substring(commaIndex + 1).trim() else ""

        val attrs = parseAttributes(headerPart)
        val tvgId = attrs["tvg-id"].orEmpty().trim()
        val tvgLogo = attrs["tvg-logo"].orEmpty().trim()
        val groupTitle = attrs["group-title"].orEmpty().trim()
        val tvgName = attrs["tvg-name"].orEmpty().trim()

        return ExtInfMeta(
            displayName = titlePart.ifBlank { tvgName },
            tvgId = tvgId,
            tvgLogo = tvgLogo,
            groupTitle = groupTitle
        )
    }

    private fun parseAttributes(text: String): Map<String, String> {
        val map = HashMap<String, String>()
        for (match in ATTR_REGEX.findAll(text)) {
            map[match.groupValues[1].lowercase()] = match.groupValues[2]
        }
        return map
    }

    private fun findLastUnquotedComma(line: String): Int {
        var inQuotes = false
        var lastComma = -1
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) lastComma = i
            }
        }
        return lastComma
    }

    private fun isSupportedStreamUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("rtsp://", ignoreCase = true) ||
            url.startsWith("rtmp://", ignoreCase = true)

    private fun detectCatalogType(url: String): CatalogType {
        val lower = url.lowercase()
        return when {
            lower.contains("/series/") -> CatalogType.SERIES
            lower.contains("/movie/") ||
                lower.endsWith(".mp4") ||
                lower.endsWith(".mkv") ||
                lower.endsWith(".avi") -> CatalogType.VOD
            else -> CatalogType.LIVE
        }
    }

    private fun extractExtension(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val lastSegment = path.substringAfterLast('/')
        val dot = lastSegment.lastIndexOf('.')
        return if (dot in 1 until lastSegment.length - 1) {
            lastSegment.substring(dot + 1).lowercase()
        } else {
            ""
        }
    }

    private fun buildCategoryKey(type: CatalogType, groupTitle: String): String =
        "${type.name.lowercase()}_${groupTitle.lowercase().hashCode().absoluteValue}"

    private data class ExtInfMeta(
        val displayName: String,
        val tvgId: String,
        val tvgLogo: String,
        val groupTitle: String
    )

    private const val BUFFER_BYTES = 32 * 1024
}
