package com.devekene.bit.media

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.devekene.bit.model.UrlInspectionResult
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

object UrlParser {

    private val mediaExtensions = setOf(
        "mp4", "m4v", "mov", "webm", "mkv", "avi", "3gp",
        "mp3", "m4a", "aac", "wav", "ogg", "flac", "opus"
    )

    private val audioExtensions = setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus")

    fun parseBatch(rawInput: String, context: Context? = null): List<UrlInspectionResult> {
        val lines = rawInput
            .split('\n', '\r')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        return lines.map { inspect(it, context) }
    }

    fun inspect(rawInput: String, context: Context? = null): UrlInspectionResult {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return UrlInspectionResult(
                isValid = false,
                normalizedUrl = "",
                sourceKind = "",
                suggestedTitle = "",
                detectedExtension = null,
                isLocalUri = false
            )
        }

        val normalized = normalizeUrl(trimmed)
        val parsedUri = runCatching { URI(normalized) }.getOrNull()
        val scheme = parsedUri?.scheme?.lowercase(Locale.ROOT) ?: ""

        val isLocal = scheme == ContentResolver.SCHEME_CONTENT || scheme == ContentResolver.SCHEME_FILE
        val isWeb = (scheme == "http" || scheme == "https") && !parsedUri?.host.isNullOrBlank()

        if (!isLocal && !isWeb) {
            return UrlInspectionResult(
                isValid = false,
                normalizedUrl = normalized,
                sourceKind = "Invalid link",
                suggestedTitle = "",
                detectedExtension = null,
                isLocalUri = false
            )
        }

        val uri = parsedUri!!
        val rawName = if (isLocal && context != null && scheme == ContentResolver.SCHEME_CONTENT) {
            resolveContentDisplayName(context, normalized) ?: extractTitleFromUri(uri)
        } else {
            extractTitleFromUri(uri)
        }

        val ext = extractExtension(rawName ?: lastPathSegment(uri))
        val cleanTitle = sanitizeTitle(rawName)
            ?: uri.host?.removePrefix("www.")?.replace('.', '_')
            ?: "bit_media"

        val sourceKind = when {
            isLocal -> "Local device file"
            ext != null && ext in audioExtensions -> "Direct ${ext.uppercase(Locale.ROOT)} audio"
            ext != null && ext in mediaExtensions -> "Direct ${ext.uppercase(Locale.ROOT)} video"
            else -> "${uri.host?.removePrefix("www.") ?: "Web"} link"
        }

        return UrlInspectionResult(
            isValid = true,
            normalizedUrl = normalized,
            sourceKind = sourceKind,
            suggestedTitle = cleanTitle,
            detectedExtension = ext,
            isLocalUri = isLocal
        )
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("http://") ||
                lower.startsWith("https://") ||
                lower.startsWith("content://") ||
                lower.startsWith("file://") -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> trimmed
        }
    }

    fun sanitizeFileBaseName(raw: String): String {
        val stripped = raw.trim()
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .take(48)
        return stripped.ifBlank { "bit_media_${System.currentTimeMillis() % 100000}" }
    }

    private fun extractTitleFromUri(uri: URI): String? {
        val queryTitle = getQueryParam(uri.rawQuery, "title")
            ?: getQueryParam(uri.rawQuery, "filename")
            ?: getQueryParam(uri.rawQuery, "name")
        if (!queryTitle.isNullOrBlank()) return queryTitle

        val lastSegment = lastPathSegment(uri)
        if (!lastSegment.isNullOrBlank() && lastSegment.length > 2) {
            return lastSegment
        }
        return null
    }

    private fun lastPathSegment(uri: URI): String? {
        val path = uri.path ?: return null
        val trimmed = path.trimEnd('/')
        if (trimmed.isEmpty()) return null
        return trimmed.substringAfterLast('/').takeIf { it.isNotBlank() }
    }

    private fun getQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        for (pair in rawQuery.split('&')) {
            val parts = pair.split('=', limit = 2)
            if (parts.size == 2 && parts[0].equals(key, ignoreCase = true)) {
                return runCatching { URLDecoder.decode(parts[1], "UTF-8") }.getOrNull()
            }
        }
        return null
    }

    private fun extractExtension(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val clean = name.substringBefore('?').substringBefore('#')
        val dotIdx = clean.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx == clean.length - 1) return null
        val ext = clean.substring(dotIdx + 1).lowercase(Locale.ROOT)
        return if (ext in mediaExtensions) ext else null
    }

    private fun sanitizeTitle(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val withoutQuery = raw.substringBefore('?').substringBefore('#')
        val withoutExt = if (withoutQuery.contains('.')) {
            withoutQuery.substringBeforeLast('.')
        } else {
            withoutQuery
        }
        val cleaned = withoutExt
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(48)
        return cleaned.ifBlank { null }
    }

    private fun resolveContentDisplayName(context: Context, uriString: String): String? {
        return runCatching {
            val androidUri = Uri.parse(uriString)
            context.contentResolver.query(
                androidUri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }
}
