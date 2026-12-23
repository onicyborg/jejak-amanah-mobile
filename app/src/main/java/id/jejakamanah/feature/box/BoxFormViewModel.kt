package id.jejakamanah.feature.box

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import id.jejakamanah.core.camera.ProcessedPhoto
import id.jejakamanah.core.database.BoxEntity
import id.jejakamanah.core.database.LocalPhotoEntity
import id.jejakamanah.core.location.GeoFix
import id.jejakamanah.core.location.LocationProvider
import id.jejakamanah.core.sync.SyncWorker
import id.jejakamanah.core.util.uuid7
import id.jejakamanah.data.repository.BoxRepository
import id.jejakamanah.data.repository.SessionRepository
import id.jejakamanah.data.repository.SessionState
import id.jejakamanah.data.repository.photos
import id.jejakamanah.domain.model.BoxForm
import id.jejakamanah.domain.model.NearbyBox
import id.jejakamanah.domain.model.PhotoKind
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PhotoSlot(val mediaId: String, val isNew: Boolean)

/** CREATE kotak baru terpasang, EDIT ubah data, PLACE pasang kotak gudang, MOVE pindah ke tempat baru. */
enum class FormMode { CREATE, EDIT, PLACE, MOVE }

data class BoxFormUi(
    val step: Int = 1,
    val form: BoxForm = BoxForm(),
    val photos: Map<String, PhotoSlot> = emptyMap(),
    val locating: Boolean = false,
    val locationError: String? = null,
    val isMock: Boolean = false,
    val nearby: List<NearbyBox> = emptyList(),
    val radiusM: Int = 20,
    val showDuplicate: Boolean = false,
    val duplicateChecked: Boolean = false,
    val offlineCheck: Boolean = false,
    val capturing: PhotoKind? = null,
    val captureId: String = uuid7(),
    val errors: Map<String, String> = emptyMap(),
    val saving: Boolean = false,
    val saved: Boolean = false,
)

@HiltViewModel
class BoxFormViewModel @Inject constructor(
    private val repo: BoxRepository,
    private val session: SessionRepository,
    private val location: LocationProvider,
    @ApplicationContext private val ctx: Context,
    handle: SavedStateHandle,
) : ViewModel() {
    private val editId: String? = handle["id"]
    val mode = when {
        editId == null -> FormMode.CREATE
        handle.get<String>("mode") == "place" -> FormMode.PLACE
        handle.get<String>("mode") == "move" -> FormMode.MOVE
        else -> FormMode.EDIT
    }
    val isEdit = mode == FormMode.EDIT
    val boxId: String = editId ?: uuid7()
    private var original: BoxEntity? = null

    private val _ui = MutableStateFlow(BoxFormUi(step = if (mode == FormMode.EDIT) 2 else 1))
    val ui = _ui.asStateFlow()
    val areas = repo.activeAreas().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val userName: String get() = (session.state.value as? SessionState.SignedIn)?.me?.displayName ?: "-"

    init {
        if (mode == FormMode.PLACE || mode == FormMode.MOVE) {
            // Tempat baru: mulai kosong; area awal = area kotak sekarang (bisa diganti).
            viewModelScope.launch {
                val b = repo.get(boxId) ?: return@launch
                original = b
                _ui.update { it.copy(form = BoxForm(areaId = b.areaId, code = b.code ?: "")) }
            }
        } else if (editId != null) {
            viewModelScope.launch {
                val b = repo.get(editId) ?: return@launch
                original = b
                _ui.update {
                    it.copy(
                        form = BoxForm(
                            placeName = b.placeName ?: "", areaId = b.areaId, lat = b.lat, lng = b.lng, accuracyM = b.gpsAccuracyM,
                            address = b.address ?: "", addressFromGoogle = b.addressSource == "GOOGLE", landmark = b.landmark ?: "",
                            code = b.code ?: "", contactName = b.contactName ?: "", contactPhone = b.contactPhone ?: "", notes = b.notes ?: "",
                            targetIntervalDays = b.targetIntervalDays?.toString() ?: "",
                        ),
                        photos = b.photos().associate { p -> p.kind to PhotoSlot(p.mediaId, false) },
                    )
                }
            }
        }
    }

    fun edit(f: (BoxForm) -> BoxForm) = _ui.update { it.copy(form = f(it.form), errors = emptyMap()) }

    suspend fun currentFix(): GeoFix? = location.current()

    fun locate() {
        _ui.update { it.copy(locating = true, locationError = null, duplicateChecked = false) }
        viewModelScope.launch {
            val fix = location.current()
            if (fix == null) {
                _ui.update { it.copy(locating = false, locationError = "Lokasi belum didapat. Pastikan GPS menyala dan Anda di tempat terbuka, lalu coba lagi.") }
                return@launch
            }
            _ui.update { it.copy(locating = false, isMock = fix.isMock, form = it.form.copy(lat = fix.lat, lng = fix.lng, accuracyM = fix.accuracyM)) }
        }
    }

    fun setPin(lat: Double, lng: Double) = _ui.update { it.copy(form = it.form.copy(lat = lat, lng = lng), duplicateChecked = false) }

    /** Langkah 1 → 2: cek kotak terdekat (BR-25). Tanpa sinyal, server yang mengecek saat sinkron. */
    fun confirmLocation() {
        val f = _ui.value.form
        if (f.lat == null || f.lng == null) return
        _ui.update { it.copy(locating = true) }
        viewModelScope.launch {
            val near = runCatching { repo.nearby(f.lat, f.lng, excludeId = if (mode == FormMode.CREATE) null else boxId) }
            val geo = if (f.address.isBlank()) repo.reverseGeocode(f.lat, f.lng) else null
            _ui.update { s ->
                val form = if (geo != null) s.form.copy(address = geo.address, addressFromGoogle = true, googlePlaceId = geo.placeId) else s.form
                near.fold(
                    onSuccess = { (list, radius) ->
                        s.copy(locating = false, form = form, nearby = list, radiusM = radius, showDuplicate = list.isNotEmpty(), duplicateChecked = true, offlineCheck = false, step = if (list.isEmpty()) 2 else 1)
                    },
                    onFailure = { s.copy(locating = false, form = form, offlineCheck = true, duplicateChecked = true, step = 2) },
                )
            }
        }
    }

    fun dismissDuplicate() = _ui.update { it.copy(showDuplicate = false, form = it.form.copy(duplicateReason = null)) }

    fun keepDespiteDuplicate(reason: String) {
        if (reason.isBlank()) return
        _ui.update { it.copy(showDuplicate = false, form = it.form.copy(duplicateReason = reason.trim()), step = 2) }
    }

    fun toPhotos() {
        val f = _ui.value.form
        val e = buildMap {
            if (f.placeName.isBlank()) put("placeName", "Isi nama tempat.")
            if (f.areaId == null) put("area", "Pilih area.")
            if (f.targetIntervalDays.isNotBlank() && (f.targetIntervalDays.toIntOrNull() ?: 0) !in 1..365) put("target", "Isi angka 1–365 hari.")
            if (mode == FormMode.MOVE && f.reason.trim().length < 3) put("reason", "Tulis alasan pindah, mis. toko pindah alamat.")
        }
        _ui.update { if (e.isEmpty()) it.copy(step = 3) else it.copy(errors = e) }
    }

    fun back() = _ui.update { it.copy(step = (it.step - 1).coerceAtLeast(if (isEdit) 2 else 1)) }

    fun startCapture(kind: PhotoKind) = _ui.update { it.copy(capturing = kind, captureId = uuid7()) }
    fun cancelCapture() = _ui.update { it.copy(capturing = null) }

    fun onCaptured(kind: PhotoKind, mediaId: String, p: ProcessedPhoto, fix: GeoFix?) {
        viewModelScope.launch {
            repo.savePhoto(
                LocalPhotoEntity(
                    mediaId = mediaId, boxId = boxId, kind = kind.name, filePath = p.file.absolutePath,
                    sha256 = p.sha256, sizeBytes = p.sizeBytes, lat = fix?.lat, lng = fix?.lng,
                    accuracyM = fix?.accuracyM, isMock = fix?.isMock ?: false, capturedAtMs = p.capturedAtMs,
                ),
            )
            _ui.update { it.copy(capturing = null, photos = it.photos + (kind.name to PhotoSlot(mediaId, true))) }
        }
    }

    val missingRequired get() = PhotoKind.entries.count { it.required && it.name !in _ui.value.photos }

    fun save() {
        val s = _ui.value
        if (s.saving || missingRequired > 0) return
        val me = (session.state.value as? SessionState.SignedIn)?.me ?: return
        val area = areas.value.firstOrNull { it.id == s.form.areaId } ?: return
        _ui.update { it.copy(saving = true) }
        viewModelScope.launch {
            val orig = original
            val refs = s.photos.map { (k, v) -> id.jejakamanah.domain.model.BoxPhotoRef(k, v.mediaId) }
            if (mode == FormMode.PLACE || mode == FormMode.MOVE) {
                repo.placeLocal(orig ?: return@launch, s.form, area, refs, moveReason = if (mode == FormMode.MOVE) s.form.reason else null)
            } else if (orig == null) {
                repo.createLocal(boxId, s.form, me, area, refs)
            } else {
                repo.updateLocal(orig, s.form, area)
                s.photos.filter { it.value.isNew }.forEach { (kind, slot) -> repo.get(boxId)?.let { repo.addPhotoLocal(it, kind, slot.mediaId) } }
            }
            SyncWorker.enqueue(ctx)
            _ui.update { it.copy(saving = false, saved = true) }
        }
    }
}
