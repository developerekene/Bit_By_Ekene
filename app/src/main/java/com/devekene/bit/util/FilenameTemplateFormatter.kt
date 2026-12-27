package com.devekene.bit.util

import com.devekene.bit.media.UrlParser
import com.devekene.bit.model.MediaFormatType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formats output filenames using user-customizable tokens:
 * {title}, {artist}, {quality}, {format}, {date}, {folder}
 */
object FilenameTemplateFormatter {

    const val DEFAULT_TEMPLATE = "{title}"

    val PRESET_TEMPLATES: List<Pair<String, String>> = listOf(
        "Clean Title" to "{title}",
        "Artist - Title" to "{artist} - {title}",
        "Title (Quality)" to "{title} ({quality})",
        "Dated Archive" to "{title}_{date}",
        "Studio Full" to "{artist} - {title} [{quality}]"
    )

    fun format(
        template: String,
        title: String,
        artist: String = "",
        quality: String = "",
        format: MediaFormatType = MediaFormatType.MP3,
        folder: String = "",
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val activeTemplate = template.trim().ifBlank { DEFAULT_TEMPLATE }
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(timestampMs))
        val cleanTitle = title.trim().ifBlank { "bit_media" }
        val cleanArtist = artist.trim()
        val cleanQuality = quality.trim().replace(" ", "")
        val cleanFolder = folder.trim()

        var rendered = activeTemplate
            .replace("{title}", cleanTitle, ignoreCase = true)
            .replace("{artist}", cleanArtist, ignoreCase = true)
            .replace("{quality}", cleanQuality, ignoreCase = true)
            .replace("{format}", format.shortLabel, ignoreCase = true)
            .replace("{date}", dateStr, ignoreCase = true)
            .replace("{folder}", cleanFolder, ignoreCase = true)

        // Clean empty separators when optional tokens like {artist} are blank
        rendered = rendered
            .replace(Regex("""^\s*[-_–—]+\s*"""), "")
            .replace(Regex("""\s*[-_–—]+\s*$"""), "")
            .replace(Regex("""\(\s*\)|\[\s*]"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()

        return UrlParser.sanitizeFileBaseName(rendered.ifBlank { cleanTitle })
    }
}
