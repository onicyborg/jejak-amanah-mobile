package id.jejakamanah.data.repository

import id.jejakamanah.core.network.apiCall
import id.jejakamanah.data.remote.api.apis.AppApi
import id.jejakamanah.domain.model.AppVersionInfo
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppInfoRepository @Inject constructor(private val api: AppApi) {
    suspend fun version(): AppVersionInfo {
        val dto = apiCall { api.appVersion() }.`data`
        return AppVersionInfo(dto.minVersion, dto.latestVersion, dto.downloadUrl)
    }
}
