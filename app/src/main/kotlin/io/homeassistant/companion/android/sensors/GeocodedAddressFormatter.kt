package io.homeassistant.companion.android.sensors

private const val ADDRESS_SEPARATOR = ", "
private const val CJK_FIRST_CHAR = 0x3400
private const val CJK_LAST_CHAR = 0x9FFF
private const val COMMA = ','
private const val FULL_WIDTH_COMMA = '，'
private const val IDEOGRAPHIC_COMMA = '、'

/**
 * Administrative parts of a geocoded address, ordered from the largest region to the smallest.
 */
internal data class GeocodedAddressParts(
    val country: String? = null,
    val adminArea: String? = null,
    val subAdminArea: String? = null,
    val locality: String? = null,
    val subLocality: String? = null,
) {
    /** Non-blank parts ordered from the largest region to the smallest. */
    val bigToSmall: List<String> =
        listOfNotNull(country, adminArea, subAdminArea, locality, subLocality)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}

/**
 * Formats a geocoded address line as smallest-region-first with comma separators.
 *
 * Geocoder implementations on Chinese devices return one unseparated line ordered from the
 * largest region to the smallest (for example `浙江省杭州市西湖区西湖街道灵隐寺`). The
 * administrative [parts] are removed from the beginning of the line and appended in reverse
 * order, so the provider's own description of the location stays first.
 *
 * Input that is not Chinese, already separated, or that does not start with the given parts is
 * returned unchanged.
 */
internal fun formatGeocodedAddress(addressLine: String?, parts: GeocodedAddressParts): String? {
    val raw = addressLine?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return when {
        raw.none { it.isCjk() } -> raw
        raw.any { it.isAddressSeparator() } -> raw
        else -> reorderChineseAddress(raw, parts)
    }
}

private fun reorderChineseAddress(raw: String, parts: GeocodedAddressParts): String {
    val levels = parts.bigToSmall
    var detail = raw
    var stripped = false
    for (level in levels) {
        if (detail.startsWith(level)) {
            detail = detail.removePrefix(level)
            stripped = true
        }
    }
    if (!stripped) return raw

    return listOf(detail.trim(' ', COMMA, FULL_WIDTH_COMMA, IDEOGRAPHIC_COMMA))
        .plus(levels.asReversed())
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(ADDRESS_SEPARATOR)
}

private fun Char.isCjk(): Boolean = code in CJK_FIRST_CHAR..CJK_LAST_CHAR

private fun Char.isAddressSeparator(): Boolean =
    this == COMMA || this == FULL_WIDTH_COMMA || this == IDEOGRAPHIC_COMMA
