package id.jejakamanah.data.repository

import id.jejakamanah.core.database.AreaDao
import id.jejakamanah.core.database.AreaEntity
import id.jejakamanah.core.network.AreaRawApi
import id.jejakamanah.core.network.apiCall
import id.jejakamanah.data.remote.api.apis.AreasApi
import id.jejakamanah.data.remote.api.models.AreaDto
import id.jejakamanah.data.remote.api.models.CreateAreaDto
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * Kelola area dari HP (tim lapangan, FR-MST-001). Butuh sinyal; hasilnya langsung disalin ke Room
 * supaya pilihan area di form kotak ikut berubah tanpa menunggu sinkron.
 */
@Singleton
class AreaRepository @Inject constructor(
    private val api: AreasApi,
    private val raw: AreaRawApi,
    private val dao: AreaDao,
) {
    suspend fun list(): List<AreaDto> = apiCall { api.areasList() }.data.also { save(it) }

    suspend fun create(code: String, name: String, description: String?): AreaDto =
        apiCall { api.areasCreate(CreateAreaDto(code, name, description)) }.data.also { save(listOf(it)) }

    /** Hanya field yang diisi yang dikirim. `description = ""` mengosongkan keterangan. */
    suspend fun update(id: String, code: String? = null, name: String? = null, description: String? = null, isActive: Boolean? = null): AreaDto {
        val body = buildJsonObject {
            code?.let { put("code", JsonPrimitive(it)) }
            name?.let { put("name", JsonPrimitive(it)) }
            description?.let { put("description", if (it.isBlank()) kotlinx.serialization.json.JsonNull else JsonPrimitive(it)) }
            isActive?.let { put("isActive", JsonPrimitive(it)) }
        }
        return apiCall { raw.patch(id, body) }.data.also { save(listOf(it)) }
    }

    private suspend fun save(list: List<AreaDto>) = dao.upsertAll(list.map { AreaEntity(it.id, it.code, it.name, it.isActive) })
}
