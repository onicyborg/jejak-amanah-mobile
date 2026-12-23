package id.jejakamanah.data.repository

import id.jejakamanah.core.database.AreaDao
import id.jejakamanah.core.database.AreaEntity
import id.jejakamanah.core.database.BoxDao
import id.jejakamanah.core.database.BoxEntity
import id.jejakamanah.core.database.LocalPhotoDao
import id.jejakamanah.core.database.LocalPhotoEntity
import id.jejakamanah.core.database.SyncOutboxDao
import id.jejakamanah.core.database.SyncOutboxEntity
import id.jejakamanah.core.network.BoxRawApi
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.core.security.TokenStore
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.remote.api.apis.BoxesApi
import id.jejakamanah.data.remote.api.apis.GeocodingApi
import id.jejakamanah.data.remote.api.apis.MediaApi
import id.jejakamanah.data.remote.api.apis.SyncApi
import id.jejakamanah.data.remote.api.models.BoxDto
import id.jejakamanah.data.remote.api.apis.MediaApi.VariantMediaUrl
import id.jejakamanah.domain.model.BoxForm
import id.jejakamanah.domain.model.BoxPhotoRef
import id.jejakamanah.domain.model.Me
import id.jejakamanah.domain.model.NearbyBox
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private val photoList = ListSerializer(BoxPhotoRef.serializer())

fun BoxEntity.photos(): List<BoxPhotoRef> = runCatching { json.decodeFromString(photoList, photosJson) }.getOrDefault(emptyList())

/** Isi operasi di antrean. */
@Serializable data class BoxOp(val boxId: String)
@Serializable data class BoxPhotoOp(val boxId: String, val kind: String, val mediaId: String)
@Serializable data class BoxUpdateOp(val boxId: String, val fields: Map<String, String?>)

/** Pasang/pindah: isian disimpan utuh di antrean (BR-35/36), karena kotak di HP bisa berubah lagi. */
@Serializable
data class BoxPlaceOp(
    val boxId: String,
    val placementId: String,
    val placeName: String,
    val areaId: String,
    val lat: Double,
    val lng: Double,
    val accuracyM: Double? = null,
    val address: String? = null,
    val addressSource: String = "MANUAL",
    val googlePlaceId: String? = null,
    val landmark: String? = null,
    val contactName: String? = null,
    val contactPhone: String? = null,
    val duplicateReason: String? = null,
    val photos: List<BoxPhotoRef> = emptyList(),
    /** Hanya untuk pindah. */
    val reason: String? = null,
)

@Serializable data class BoxWithdrawOp(val boxId: String, val reason: String)

object OpType {
    const val BOX_CREATE = "BOX_CREATE"
    const val BOX_UPDATE = "BOX_UPDATE"
    const val BOX_PHOTO = "BOX_PHOTO"
    const val BOX_PLACE = "BOX_PLACE"
    const val BOX_MOVE = "BOX_MOVE"
    const val BOX_WITHDRAW = "BOX_WITHDRAW"

    /** Jenis operasi kotak dan id kotaknya (antrean M24, urutan kirim). */
    fun boxIdOf(type: String, payload: String): String? = when (type) {
        BOX_CREATE -> json.decodeFromString(BoxOp.serializer(), payload).boxId
        BOX_UPDATE -> json.decodeFromString(BoxUpdateOp.serializer(), payload).boxId
        BOX_PHOTO -> json.decodeFromString(BoxPhotoOp.serializer(), payload).boxId
        BOX_PLACE, BOX_MOVE -> json.decodeFromString(BoxPlaceOp.serializer(), payload).boxId
        BOX_WITHDRAW -> json.decodeFromString(BoxWithdrawOp.serializer(), payload).boxId
        else -> null
    }
}

data class HistoryItem(val title: String, val note: String?, val actor: String, val atIso: String)

@Singleton
class BoxRepository @Inject constructor(
    private val boxes: BoxDao,
    private val areas: AreaDao,
    private val photos: LocalPhotoDao,
    private val outbox: SyncOutboxDao,
    private val tokens: TokenStore,
    private val syncApi: SyncApi,
    private val boxesApi: BoxesApi,
    private val mediaApi: MediaApi,
    private val geoApi: GeocodingApi,
    private val rawApi: BoxRawApi,
) {
    fun observeAll(): Flow<List<BoxEntity>> = boxes.observeAll()
    fun search(q: String, areaId: String?, status: String?) = boxes.search(q, areaId, status)
    fun observe(id: String) = boxes.observe(id)
    fun activeAreas(): Flow<List<AreaEntity>> = areas.observeActive()
    fun localPhotos(boxId: String) = photos.observeForBox(boxId)
    suspend fun get(id: String) = boxes.get(id)
    suspend fun byCode(code: String) = boxes.byCode(code)

    /** Tarik perubahan sejak kursor terakhir (GET /sync/pull), halaman demi halaman. */
    suspend fun pull() {
        var cursor = tokens.pullCursor()
        do {
            val page = apiCall { syncApi.syncPull(cursor) }.data
            areas.upsertAll(page.areas.map { AreaEntity(it.id, it.code, it.name, it.isActive) })
            val skip = boxes.pendingIds().toSet()
            boxes.upsertAll(page.boxes.filter { it.id !in skip }.map { it.toEntity() })
            cursor = page.nextCursor
            tokens.setPullCursor(cursor)
        } while (page.hasMore)
    }

    /** Simpan kotak baru di HP lalu antre untuk dikirim (FR-BOX-001/002). Jalan tanpa sinyal. */
    suspend fun createLocal(id: String, form: BoxForm, me: Me, area: AreaEntity, photoRefs: List<BoxPhotoRef>) {
        val now = System.currentTimeMillis()
        boxes.upsert(
            BoxEntity(
                id = id,
                code = form.code.trim().ifBlank { null },
                placeName = form.placeName.trim(),
                areaId = area.id, areaCode = area.code, areaName = area.name,
                lat = form.lat!!, lng = form.lng!!, gpsAccuracyM = form.accuracyM,
                address = form.address.trim().ifBlank { null },
                addressSource = if (form.addressFromGoogle) "GOOGLE" else "MANUAL",
                landmark = form.landmark.trim().ifBlank { null },
                contactName = form.contactName.trim().ifBlank { null },
                contactPhone = form.contactPhone.trim().ifBlank { null },
                notes = form.notes.trim().ifBlank { null },
                targetIntervalDays = form.targetIntervalDays.toIntOrNull(),
                status = "ACTIVE", lastPickedAtMs = null,
                createdById = me.id, createdByName = me.fullName,
                createdAtMs = now, updatedAtMs = now,
                photosJson = json.encodeToString(photoList, photoRefs),
                duplicateOverrideReason = form.duplicateReason,
                pendingSync = true,
            ),
        )
        enqueue(OpType.BOX_CREATE, json.encodeToString(BoxOp.serializer(), BoxOp(id)))
    }

    /** Ubah data kotak. Kotak yang belum terkirim cukup diubah di HP: operasi "buat" memakai isian terbaru. */
    suspend fun updateLocal(box: BoxEntity, form: BoxForm, area: AreaEntity) {
        val updated = box.copy(
            placeName = form.placeName.trim(),
            areaId = area.id, areaCode = area.code, areaName = area.name,
            address = form.address.trim().ifBlank { null },
            addressSource = if (form.address.trim() == (box.address ?: "")) box.addressSource else "MANUAL",
            landmark = form.landmark.trim().ifBlank { null },
            contactName = form.contactName.trim().ifBlank { null },
            contactPhone = form.contactPhone.trim().ifBlank { null },
            notes = form.notes.trim().ifBlank { null },
            targetIntervalDays = form.targetIntervalDays.toIntOrNull(),
            updatedAtMs = System.currentTimeMillis(),
            pendingSync = true,
        )
        boxes.upsert(updated)
        if (hasPendingCreate(box.id)) return
        val fields = buildMap {
            fun put(k: String, old: Any?, new: Any?) { if (old != new) this[k] = new?.toString() }
            put("placeName", box.placeName, updated.placeName)
            put("areaId", box.areaId, updated.areaId)
            put("address", box.address, updated.address)
            put("landmark", box.landmark, updated.landmark)
            put("contactName", box.contactName, updated.contactName)
            put("contactPhone", box.contactPhone, updated.contactPhone)
            put("notes", box.notes, updated.notes)
            put("targetIntervalDays", box.targetIntervalDays, updated.targetIntervalDays)
        }
        if (fields.isEmpty()) {
            boxes.upsert(updated.copy(pendingSync = false))
            return
        }
        enqueue(OpType.BOX_UPDATE, json.encodeToString(BoxUpdateOp.serializer(), BoxUpdateOp(box.id, fields)))
    }

    /** Kotak gudang (FR-BOX-001, BR-37): cukup kode stiker; area opsional, tanpa lokasi dan foto. */
    suspend fun createStoredLocal(id: String, code: String, area: AreaEntity?, notes: String, me: Me) {
        val now = System.currentTimeMillis()
        boxes.upsert(
            BoxEntity(
                id = id, code = code.trim().uppercase(), placeName = null,
                areaId = area?.id, areaCode = area?.code, areaName = area?.name,
                lat = null, lng = null, gpsAccuracyM = null, address = null, addressSource = "MANUAL", landmark = null,
                contactName = null, contactPhone = null, notes = notes.trim().ifBlank { null }, targetIntervalDays = null,
                status = "STORED", lastPickedAtMs = null, createdById = me.id, createdByName = me.fullName,
                createdAtMs = now, updatedAtMs = now, photosJson = "[]", duplicateOverrideReason = null, pendingSync = true,
            ),
        )
        enqueue(OpType.BOX_CREATE, json.encodeToString(BoxOp.serializer(), BoxOp(id)))
    }

    /**
     * Pasang kotak gudang di tempat titipan (FR-BOX-017), atau pindah kotak terpasang ke tempat baru
     * (FR-BOX-019, [moveReason] wajib). Tersimpan di HP dulu; dikirim berurutan setelah pengambilan.
     */
    suspend fun placeLocal(box: BoxEntity, form: BoxForm, area: AreaEntity, photoRefs: List<BoxPhotoRef>, moveReason: String? = null) {
        val op = BoxPlaceOp(
            boxId = box.id, placementId = uuid7(), placeName = form.placeName.trim(), areaId = area.id,
            lat = form.lat!!, lng = form.lng!!, accuracyM = form.accuracyM,
            address = form.address.trim().ifBlank { null },
            addressSource = if (form.addressFromGoogle) "GOOGLE" else "MANUAL", googlePlaceId = form.googlePlaceId,
            landmark = form.landmark.trim().ifBlank { null },
            contactName = form.contactName.trim().ifBlank { null }, contactPhone = form.contactPhone.trim().ifBlank { null },
            duplicateReason = form.duplicateReason, photos = photoRefs, reason = moveReason?.trim(),
        )
        boxes.upsert(
            box.copy(
                placeName = op.placeName, areaId = area.id, areaCode = area.code, areaName = area.name,
                lat = op.lat, lng = op.lng, gpsAccuracyM = op.accuracyM, address = op.address, addressSource = op.addressSource,
                landmark = op.landmark, contactName = op.contactName, contactPhone = op.contactPhone,
                status = "ACTIVE", photosJson = json.encodeToString(photoList, photoRefs),
                duplicateOverrideReason = op.duplicateReason, updatedAtMs = System.currentTimeMillis(), pendingSync = true,
            ),
        )
        enqueue(if (moveReason != null) OpType.BOX_MOVE else OpType.BOX_PLACE, json.encodeToString(BoxPlaceOp.serializer(), op))
    }

    /** Tarik kotak dari tempatnya (FR-BOX-018): kotak kembali ke gudang, area tetap. */
    suspend fun withdrawLocal(box: BoxEntity, reason: String) {
        boxes.upsert(
            box.copy(
                placeName = null, lat = null, lng = null, gpsAccuracyM = null, address = null, addressSource = "MANUAL",
                landmark = null, contactName = null, contactPhone = null, status = "STORED", photosJson = "[]",
                duplicateOverrideReason = null, updatedAtMs = System.currentTimeMillis(), pendingSync = true,
            ),
        )
        enqueue(OpType.BOX_WITHDRAW, json.encodeToString(BoxWithdrawOp.serializer(), BoxWithdrawOp(box.id, reason.trim())))
    }

    /** Tambah/ganti foto kotak (FR-BOX-009): foto lama dinonaktifkan server, bukan dihapus. */
    suspend fun addPhotoLocal(box: BoxEntity, kind: String, mediaId: String) {
        val refs = box.photos().filterNot { it.kind == kind } + BoxPhotoRef(kind, mediaId)
        boxes.upsert(box.copy(photosJson = json.encodeToString(photoList, refs), pendingSync = true, updatedAtMs = System.currentTimeMillis()))
        if (hasPendingCreate(box.id)) return
        enqueue(OpType.BOX_PHOTO, json.encodeToString(BoxPhotoOp.serializer(), BoxPhotoOp(box.id, kind, mediaId)))
    }

    suspend fun savePhoto(p: LocalPhotoEntity) = photos.insert(p)

    private suspend fun hasPendingCreate(boxId: String) = outbox.pending().any {
        it.type == OpType.BOX_CREATE && json.decodeFromString(BoxOp.serializer(), it.payloadJson).boxId == boxId
    }

    private suspend fun enqueue(type: String, payload: String) {
        outbox.insert(SyncOutboxEntity(opId = uuid7(), type = type, payloadJson = payload, createdAtEpochMs = System.currentTimeMillis()))
    }

    /** Alasan duplikat diisi setelah server menolak (BR-25): perbarui kotak lalu kirim ulang. */
    suspend fun setDuplicateReason(opId: String, boxId: String, reason: String) {
        boxes.get(boxId)?.let { boxes.upsert(it.copy(duplicateOverrideReason = reason)) }
        val op = outbox.pending().firstOrNull { it.opId == opId } ?: return
        val payload = when (op.type) {
            OpType.BOX_PLACE, OpType.BOX_MOVE ->
                json.encodeToString(BoxPlaceOp.serializer(), json.decodeFromString(BoxPlaceOp.serializer(), op.payloadJson).copy(duplicateReason = reason))
            else -> json.encodeToString(BoxOp.serializer(), BoxOp(boxId))
        }
        outbox.updatePayload(opId, payload)
    }

    /** FR-BOX-004: kotak aktif terdekat (butuh sinyal; tanpa sinyal dicek server saat sinkron). */
    suspend fun nearby(lat: Double, lng: Double, excludeId: String? = null): Pair<List<NearbyBox>, Int> {
        val res = apiCall {
            boxesApi.boxesDuplicates(lat, lng, excludeId?.let(java.util.UUID::fromString))
        }
        return res.data.map { NearbyBox(it.id, it.code, it.placeName, it.distanceM.toInt()) } to res.radiusM.toInt()
    }

    /** FR-BOX-006: alamat otomatis lewat backend; null bila tidak tersedia. */
    suspend fun reverseGeocode(lat: Double, lng: Double) =
        runCatching { apiCall { geoApi.geocodingReverse(lat, lng) }.data }.getOrNull()

    suspend fun photoUrl(mediaId: String, thumb: Boolean): String? = photos.get(mediaId)?.filePath?.let { "file://$it" }
        ?: runCatching {
            apiCall { mediaApi.mediaUrl(mediaId, if (thumb) VariantMediaUrl.thumb else VariantMediaUrl.full) }.data.url
        }.getOrNull()

    suspend fun history(boxId: String): List<HistoryItem> {
        val data = apiCall { rawApi.history(boxId) }["data"]!!.jsonArray
        return data.map { el ->
            val o = el.jsonObject
            HistoryItem(
                title = HISTORY_LABEL[o["changeType"]?.jsonPrimitive?.contentOrNull] ?: "Perubahan",
                note = o["note"]?.jsonPrimitive?.contentOrNull,
                actor = (o["actor"] as? JsonObject)?.get("fullName")?.jsonPrimitive?.contentOrNull ?: "-",
                atIso = o["createdAt"]?.jsonPrimitive?.contentOrNull ?: "",
            )
        }
    }
}

private val HISTORY_LABEL = mapOf(
    "CREATED" to "Kotak didaftarkan",
    "UPDATED" to "Data diubah",
    "LOCATION_CHANGED" to "Lokasi diubah",
    "STATUS_CHANGED" to "Status diubah",
    "PHOTO_ADDED" to "Foto ditambah",
    "PHOTO_REPLACED" to "Foto diganti",
    "VERIFIED" to "Data diverifikasi",
    "PLACED" to "Dipasang",
    "REMOVED" to "Ditarik dari tempat",
)

fun BoxDto.toEntity() = BoxEntity(
    id = id,
    code = code,
    placeName = placeName,
    areaId = area?.id, areaCode = area?.code, areaName = area?.name,
    lat = lat?.toDouble(), lng = lng?.toDouble(), gpsAccuracyM = gpsAccuracyM?.toDouble(),
    address = address,
    addressSource = addressSource.value,
    landmark = landmark, contactName = contactName, contactPhone = contactPhone, notes = notes,
    picUserId = pic?.id, picUserName = pic?.fullName,
    targetIntervalDays = targetIntervalDays?.toInt(),
    status = status.value,
    lastPickedAtMs = lastPickedAt?.toInstant()?.toEpochMilli(),
    createdById = createdBy.id, createdByName = createdBy.fullName,
    createdAtMs = createdAt.toInstant().toEpochMilli(),
    updatedAtMs = updatedAt.toInstant().toEpochMilli(),
    photosJson = json.encodeToString(photoList, photos.filter { it.isActive }.map { BoxPhotoRef(it.kind.value, it.mediaId) }),
    duplicateOverrideReason = duplicateOverrideReason,
    pendingSync = false,
)
