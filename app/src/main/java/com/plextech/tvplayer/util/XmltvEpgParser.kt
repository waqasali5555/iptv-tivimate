package com.plextech.tvplayer.util

import android.util.Xml
import com.plextech.tvplayer.data.local.EpgProgramEntity
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/**
 * Memory-efficient streaming XMLTV EPG parser built on Android's [XmlPullParser].
 * Automatically detects GZIP streams (`.xml.gz`) and flushes parsed programs in batches
 * so large provider EPG files never trigger OutOfMemoryError.
 */
object XmltvEpgParser {

    private const val DEFAULT_BATCH_SIZE = 1000
    private const val PAST_RETENTION_MS = 12L * 60L * 60L * 1000L

    suspend fun parseStreaming(
        rawStream: InputStream,
        playlistSlot: Int,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        nowMillis: Long = System.currentTimeMillis(),
        onBatchReady: suspend (List<EpgProgramEntity>) -> Unit
    ): Int {
        val minEndTimeMillis = nowMillis - PAST_RETENTION_MS
        val buffered = BufferedInputStream(rawStream, 32 * 1024)
        val effectiveStream = unwrapGzipIfPresent(buffered)

        var totalInserted = 0
        val batch = ArrayList<EpgProgramEntity>(batchSize)

        effectiveStream.use { stream ->
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(stream, null)
            }

            var eventType = parser.eventType
            var insideProgramme = false
            var currentChannelId = ""
            var currentStartMs = 0L
            var currentEndMs = 0L
            var currentTitle = ""
            var currentDesc = ""

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "programme" -> {
                                insideProgramme = true
                                currentChannelId = parser.getAttributeValue(null, "channel").orEmpty().trim()
                                currentStartMs = parseXmltvTimestamp(parser.getAttributeValue(null, "start"))
                                currentEndMs = parseXmltvTimestamp(parser.getAttributeValue(null, "stop"))
                                currentTitle = ""
                                currentDesc = ""
                            }
                            "title" -> if (insideProgramme) {
                                currentTitle = readSafeText(parser)
                            }
                            "desc" -> if (insideProgramme) {
                                currentDesc = readSafeText(parser)
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        if (parser.name == "programme" && insideProgramme) {
                            insideProgramme = false
                            if (currentChannelId.isNotEmpty() &&
                                currentStartMs > 0L &&
                                currentEndMs > currentStartMs &&
                                currentEndMs >= minEndTimeMillis &&
                                currentTitle.isNotEmpty()
                            ) {
                                batch.add(
                                    EpgProgramEntity(
                                        playlistSlot = playlistSlot,
                                        epgChannelId = currentChannelId,
                                        title = currentTitle,
                                        description = currentDesc,
                                        startTimeMillis = currentStartMs,
                                        endTimeMillis = currentEndMs
                                    )
                                )
                                if (batch.size >= batchSize) {
                                    onBatchReady(batch.toList())
                                    totalInserted += batch.size
                                    batch.clear()
                                }
                            }
                        }
                    }
                }
                eventType = parser.next()
            }

            if (batch.isNotEmpty()) {
                onBatchReady(batch.toList())
                totalInserted += batch.size
                batch.clear()
            }
        }

        return totalInserted
    }

    private fun readSafeText(parser: XmlPullParser): String {
        return runCatching {
            parser.nextText()?.trim().orEmpty()
        }.getOrDefault("")
    }

    private fun unwrapGzipIfPresent(stream: BufferedInputStream): InputStream {
        stream.mark(2)
        val b0 = stream.read()
        val b1 = stream.read()
        stream.reset()
        return if (b0 == 0x1F && b1 == 0x8B) {
            GZIPInputStream(stream)
        } else {
            stream
        }
    }

    /**
     * Parses XMLTV timestamps such as `20261127143000 +0000`, `20261127143000 +0500`, or `20261127143000`.
     */
    fun parseXmltvTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()
        if (trimmed.length < 14) return 0L

        val year = trimmed.substring(0, 4).toIntOrNull() ?: return 0L
        val month = trimmed.substring(4, 6).toIntOrNull() ?: return 0L
        val day = trimmed.substring(6, 8).toIntOrNull() ?: return 0L
        val hour = trimmed.substring(8, 10).toIntOrNull() ?: return 0L
        val minute = trimmed.substring(10, 12).toIntOrNull() ?: return 0L
        val second = trimmed.substring(12, 14).toIntOrNull() ?: return 0L

        var offsetMillis = 0L
        val spaceIdx = trimmed.indexOf(' ')
        if (spaceIdx != -1 && trimmed.length >= spaceIdx + 6) {
            val tz = trimmed.substring(spaceIdx + 1).trim()
            if (tz.length >= 5 && (tz[0] == '+' || tz[0] == '-')) {
                val sign = if (tz[0] == '+') 1L else -1L
                val tzHours = tz.substring(1, 3).toLongOrNull() ?: 0L
                val tzMins = tz.substring(3, 5).toLongOrNull() ?: 0L
                offsetMillis = sign * ((tzHours * 60L) + tzMins) * 60_000L
            }
        }

        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, hour, minute, second)
        }
        return cal.timeInMillis - offsetMillis
    }
}
