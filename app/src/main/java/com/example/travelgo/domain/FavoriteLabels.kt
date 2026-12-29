package com.example.travelgo.domain

import java.text.Collator
import java.util.Locale

const val HOME_LABEL = "Nhà"
const val WORK_LABEL = "Nơi làm"
const val LEGACY_WORK_LABEL = "Nơi làm việc"
const val OTHER_GROUP = "Khác"

val RESERVED_FAVORITE_LABELS: Set<String> = setOf(HOME_LABEL, WORK_LABEL)

private val vietnameseLocale: Locale = Locale.forLanguageTag("vi-VN")
private val multiWhitespace = Regex("\\s+")

data class FavoritePlace(
    val id: Long,
    val name: String,
    val label: String?,
    val group: String?,
    val lat: Double,
    val lng: Double,
    val createdAt: Long
) {
    fun formattedCoordinates(): String = String.format(Locale.US, "%.5f, %.5f", lat, lng)
}

data class FavoriteGroup(
    val title: String,
    val items: List<FavoritePlace>
)

private fun collapseWhitespace(raw: String): String =
    raw.trim().replace(multiWhitespace, " ")

/**
 * Chuẩn hoá nhãn địa điểm yêu thích:
 * - Chuỗi rỗng/khoảng trắng -> `null`
 * - `"nhà"` (không phân biệt hoa/thường, bỏ khoảng trắng thừa) -> [HOME_LABEL]
 * - `"nơi làm việc"` (không phân biệt hoa/thường, bỏ khoảng trắng thừa) -> [WORK_LABEL]
 * - Nhãn tuỳ chỉnh khác (kể cả `"nha"` không dấu) được giữ nguyên sau khi gọn khoảng trắng.
 */
fun normalizeFavoriteLabel(raw: String?): String? {
    val cleaned = raw?.let(::collapseWhitespace)?.takeIf { it.isNotEmpty() } ?: return null
    return when (cleaned.lowercase(vietnameseLocale)) {
        HOME_LABEL.lowercase(vietnameseLocale) -> HOME_LABEL
        WORK_LABEL.lowercase(vietnameseLocale),
        LEGACY_WORK_LABEL.lowercase(vietnameseLocale) -> WORK_LABEL
        else -> cleaned
    }
}

fun isReservedFavoriteLabel(label: String?): Boolean =
    normalizeFavoriteLabel(label) in RESERVED_FAVORITE_LABELS

fun normalizeFavoriteGroup(raw: String?): String? =
    raw?.let(::collapseWhitespace)?.takeIf { it.isNotEmpty() }

/**
 * Khi người dùng xoá trắng ô tên, tự lấy lại tên mặc định (tên trạm hoặc địa chỉ).
 * Nếu cả hai đều trống thì trả về chuỗi toạ độ.
 */
fun resolveFavoriteName(
    inputName: String,
    defaultName: String,
    lat: Double? = null,
    lng: Double? = null
): String {
    val trimmedInput = collapseWhitespace(inputName)
    if (trimmedInput.isNotEmpty()) return trimmedInput
    val trimmedDefault = collapseWhitespace(defaultName)
    if (trimmedDefault.isNotEmpty()) return trimmedDefault
    return if (lat != null && lng != null) {
        String.format(Locale.US, "%.5f, %.5f", lat, lng)
    } else {
        ""
    }
}

/**
 * Tìm địa điểm khác đang nắm giữ [label] nếu [label] là Nhãn dành riêng (`Nhà` hoặc `Nơi làm việc`).
 */
fun findReservedLabelConflict(
    places: List<FavoritePlace>,
    label: String?,
    excludePlaceId: Long? = null
): FavoritePlace? {
    val normalized = normalizeFavoriteLabel(label) ?: return null
    if (normalized !in RESERVED_FAVORITE_LABELS) return null
    return places.firstOrNull {
        it.id != excludePlaceId && normalizeFavoriteLabel(it.label) == normalized
    }
}

/**
 * Gán [label] cho địa điểm có mã [placeId] mà không tạo bản ghi mới:
 * - Nếu [label] thuộc `{Nhà, Nơi làm việc}` và đã có địa điểm khác mang nhãn đó,
 *   gỡ nhãn khỏi địa điểm cũ rồi gán cho [placeId].
 * - Nếu [placeId] không tồn tại trong [places], giữ nguyên danh sách.
 * - Nếu [placeId] đã mang sẵn nhãn đó (và không có bản ghi khác trùng nhãn dành riêng), trả nguyên danh sách (no-op).
 * - Nhãn tuỳ chỉnh được phép trùng nhau giữa nhiều địa điểm.
 */
fun assignReservedLabel(
    places: List<FavoritePlace>,
    placeId: Long,
    label: String?
): List<FavoritePlace> {
    val target = places.firstOrNull { it.id == placeId } ?: return places
    val normalized = normalizeFavoriteLabel(label)
    val isReserved = normalized in RESERVED_FAVORITE_LABELS

    if (isReserved) {
        val targetAlreadyHasLabel = normalizeFavoriteLabel(target.label) == normalized
        val otherHasLabel = places.any {
            it.id != placeId && normalizeFavoriteLabel(it.label) == normalized
        }
        if (targetAlreadyHasLabel && !otherHasLabel) {
            return if (target.label == normalized) places else places.map {
                if (it.id == placeId) it.copy(label = normalized) else it
            }
        }
        return places.map { place ->
            when {
                place.id == placeId -> place.copy(label = normalized)
                normalizeFavoriteLabel(place.label) == normalized -> place.copy(label = null)
                else -> place
            }
        }
    }

    if (target.label == normalized) return places
    return places.map { place ->
        if (place.id == placeId) place.copy(label = normalized) else place
    }
}

/**
 * Gom nhóm danh sách địa điểm yêu thích theo thứ tự:
 * `Nhà` -> `Nơi làm việc` -> nhãn/nhóm tuỳ chỉnh theo bảng chữ cái tiếng Việt -> `Khác`.
 *
 * Quy tắc xác định nhóm cho từng mục:
 * - Nếu có Nhãn dành riêng (`Nhà` hoặc `Nơi làm việc`) -> vào nhóm tương ứng.
 * - Ngược lại, dùng `group` nếu đã đặt, hoặc dùng `label` tuỳ chỉnh nếu có.
 * - Nếu cả hai đều trống -> `Khác`.
 */
fun groupFavoritePlaces(places: List<FavoritePlace>): List<FavoriteGroup> {
    if (places.isEmpty()) return emptyList()
    val collator = Collator.getInstance(vietnameseLocale).apply {
        strength = Collator.SECONDARY
    }

    val grouped = places.groupBy { place ->
        val normalizedLabel = normalizeFavoriteLabel(place.label)
        when (normalizedLabel) {
            HOME_LABEL, WORK_LABEL -> normalizedLabel
            else -> normalizeFavoriteGroup(place.group) ?: normalizedLabel ?: OTHER_GROUP
        }
    }

    val sortedKeys = grouped.keys.sortedWith { a, b ->
        val rankA = groupRank(a)
        val rankB = groupRank(b)
        if (rankA != rankB) rankA.compareTo(rankB) else collator.compare(a, b)
    }

    return sortedKeys.map { key ->
        val sortedItems = grouped.getValue(key).sortedWith { a, b ->
            val nameCmp = collator.compare(a.name, b.name)
            if (nameCmp != 0) nameCmp else a.id.compareTo(b.id)
        }
        FavoriteGroup(title = key, items = sortedItems)
    }
}

private fun groupRank(title: String): Int = when (title) {
    HOME_LABEL -> 0
    WORK_LABEL -> 1
    OTHER_GROUP -> 3
    else -> 2
}

/**
 * Trả cặp `(Nhà, Nơi làm việc)` khi cả hai Nhãn dành riêng đều đã được gán; ngược lại trả `null`.
 */
fun commutePair(places: List<FavoritePlace>): Pair<FavoritePlace, FavoritePlace>? {
    val home = places.firstOrNull { normalizeFavoriteLabel(it.label) == HOME_LABEL } ?: return null
    val work = places.firstOrNull { normalizeFavoriteLabel(it.label) == WORK_LABEL } ?: return null
    return home to work
}
