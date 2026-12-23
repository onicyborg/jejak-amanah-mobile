package id.jejakamanah.domain.model

import kotlinx.serialization.Serializable

enum class PhotoKind(val label: String, val required: Boolean) {
    POSITION("Posisi kotak", true),
    STOREFRONT("Tampak depan", true),
    CLOSEUP("Close-up kotak", false),
    LANDMARK("Patokan", false),
}

@Serializable
data class BoxPhotoRef(val kind: String, val mediaId: String)

val BOX_STATUS_LABEL = mapOf(
    "ACTIVE" to "Terpasang",
    "STORED" to "Di gudang",
    "DAMAGED" to "Rusak",
    "LOST" to "Hilang",
    "INACTIVE" to "Nonaktif",
)

/** Isian form tambah/ubah kotak (M09). */
data class BoxForm(
    val placeName: String = "",
    val areaId: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracyM: Double? = null,
    val address: String = "",
    val addressFromGoogle: Boolean = false,
    val googlePlaceId: String? = null,
    val landmark: String = "",
    val code: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val notes: String = "",
    val targetIntervalDays: String = "",
    val duplicateReason: String? = null,
    /** Alasan pindah (hanya saat memindahkan kotak). */
    val reason: String = "",
)

data class NearbyBox(val id: String, val code: String, val placeName: String, val distanceM: Int)
