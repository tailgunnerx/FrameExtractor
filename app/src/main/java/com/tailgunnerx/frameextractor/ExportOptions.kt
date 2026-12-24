package com.tailgunnerx.frameextractor

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal data class ExportOptions(
    val tree: String? = null,
    val folder: String? = null,
    val captureTime: Long? = null
)

internal fun videoFolder(base: String?): String {
    val name = base.orEmpty().replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
        .trim { it.isWhitespace() || it == '.' }
    return name.take(60).trimEnd { it.isHighSurrogate() || it == '.' || it.isWhitespace() }
        .ifEmpty { "Video" }
}

// MediaMetadataRetriever usually returns UTC in basic ISO 8601 form.
internal fun parseCaptureTime(value: String?): Long? {
    val raw = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val match = Regex("""(\d{4})-?(\d{2})-?(\d{2})T(\d{2}):?(\d{2}):?(\d{2})(?:\.(\d+))?(Z|[+-]\d{2}:?\d{2})?""")
        .matchEntire(raw) ?: return null
    val fields = match.groupValues
    val millis = fields[7].take(3).padEnd(3, '0')
    val offset = fields[8].takeIf { it.isNotEmpty() && it != "Z" }?.replace(":", "") ?: "+0000"
    val normalized = fields.subList(1, 7).joinToString("") + millis + offset
    val parser = SimpleDateFormat("yyyyMMddHHmmssSSSZ", Locale.US).apply {
        isLenient = false
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val pos = ParsePosition(0)
    return parser.parse(normalized, pos)?.time?.takeIf { pos.index == normalized.length && it > 0 }
}

internal fun uniqueName(name: String, exists: (String) -> Boolean): String {
    var candidate = name
    var count = 1
    while (exists(candidate)) {
        candidate = "${name.removeSuffix(".png")} (${count++}).png"
    }
    return candidate
}
