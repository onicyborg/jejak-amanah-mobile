package id.jejakamanah.core.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import id.jejakamanah.BuildConfig
import id.jejakamanah.data.remote.api.apis.AppApi
import id.jejakamanah.data.remote.api.apis.AreasApi
import id.jejakamanah.data.remote.api.apis.AuthApi
import id.jejakamanah.data.remote.api.apis.BoxesApi
import id.jejakamanah.data.remote.api.apis.GeocodingApi
import id.jejakamanah.data.remote.api.apis.MediaApi
import id.jejakamanah.data.remote.api.apis.SyncApi
import id.jejakamanah.data.remote.api.infrastructure.Serializer
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import id.jejakamanah.data.remote.api.models.BoxResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.Path

/**
 * Dua panggilan dengan JSON mentah karena keterbatasan generator:
 * riwayat (before/after = objek bebas) dan PATCH kotak (hanya field yang berubah; DTO hasil generate
 * mengirim semua field kosong sebagai null sehingga bisa menghapus isi yang tidak diubah).
 */
interface BoxRawApi {
    @GET("api/v1/boxes/{id}/history")
    suspend fun history(@Path("id") id: String): Response<JsonObject>

    @PATCH("api/v1/boxes/{id}")
    suspend fun patch(@Path("id") id: String, @Body body: JsonObject): Response<BoxResponse>
}

/** PATCH area hanya mengirim field yang berubah (DTO hasil generate mengirim null untuk field kosong). */
interface AreaRawApi {
    @PATCH("api/v1/areas/{id}")
    suspend fun patch(@Path("id") id: String, @Body body: JsonObject): Response<id.jejakamanah.data.remote.api.models.AreaResponse>
}

/** Retrofit menolak @Body pada @DELETE hasil generate; hapus pengambilan butuh alasan di body (FR-TRIP-007). */
interface TripRawApi {
    @retrofit2.http.HTTP(method = "DELETE", path = "api/v1/trips/{id}/pickups/{pickupId}", hasBody = true)
    suspend fun removePickup(
        @Path("id") id: String,
        @Path("pickupId") pickupId: String,
        @Body body: id.jejakamanah.data.remote.api.models.RemovePickupDto,
    ): Response<id.jejakamanah.data.remote.api.models.TripResponse>
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun okHttp(auth: AuthInterceptor, authenticator: TokenAuthenticator): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(auth)
        .authenticator(authenticator)
        .apply {
            // Log hanya di debug, tanpa isi body dan tanpa token (NFR-SEC-13).
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader("Authorization")
                    },
                )
            }
        }
        .build()

    /** Untuk PUT ke URL presigned storage: tanpa token aplikasi. */
    @Provides
    @Singleton
    @Named("upload")
    fun uploadClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun retrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(Serializer.kotlinxSerializationJson.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides @Singleton fun appApi(r: Retrofit): AppApi = r.create(AppApi::class.java)
    @Provides @Singleton fun authApi(r: Retrofit): AuthApi = r.create(AuthApi::class.java)
    @Provides @Singleton fun boxesApi(r: Retrofit): BoxesApi = r.create(BoxesApi::class.java)
    @Provides @Singleton fun mediaApi(r: Retrofit): MediaApi = r.create(MediaApi::class.java)
    @Provides @Singleton fun syncApi(r: Retrofit): SyncApi = r.create(SyncApi::class.java)
    @Provides @Singleton fun geocodingApi(r: Retrofit): GeocodingApi = r.create(GeocodingApi::class.java)
    @Provides @Singleton fun boxRawApi(r: Retrofit): BoxRawApi = r.create(BoxRawApi::class.java)
    @Provides @Singleton fun areasApi(r: Retrofit): AreasApi = r.create(AreasApi::class.java)
    @Provides @Singleton fun areaRawApi(r: Retrofit): AreaRawApi = r.create(AreaRawApi::class.java)
    @Provides @Singleton fun tripRawApi(r: Retrofit): TripRawApi = r.create(TripRawApi::class.java)
    @Provides @Singleton fun tripsApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.TripsApi = r.create(id.jejakamanah.data.remote.api.apis.TripsApi::class.java)
    @Provides @Singleton fun cashApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.CashApi = r.create(id.jejakamanah.data.remote.api.apis.CashApi::class.java)
    @Provides @Singleton fun countingsApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.CountingsApi = r.create(id.jejakamanah.data.remote.api.apis.CountingsApi::class.java)
    @Provides @Singleton fun batchesApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.BatchesApi = r.create(id.jejakamanah.data.remote.api.apis.BatchesApi::class.java)
    @Provides @Singleton fun notificationsApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.NotificationsApi = r.create(id.jejakamanah.data.remote.api.apis.NotificationsApi::class.java)
    @Provides @Singleton fun teamsApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.TeamsApi = r.create(id.jejakamanah.data.remote.api.apis.TeamsApi::class.java)
    @Provides @Singleton fun serahTerimaApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.SerahTerimaApi = r.create(id.jejakamanah.data.remote.api.apis.SerahTerimaApi::class.java)
    @Provides @Singleton fun setoranBankApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.SetoranBankApi = r.create(id.jejakamanah.data.remote.api.apis.SetoranBankApi::class.java)
    @Provides @Singleton fun dashboardApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.DashboardApi = r.create(id.jejakamanah.data.remote.api.apis.DashboardApi::class.java)
    @Provides @Singleton fun usersApi(r: Retrofit): id.jejakamanah.data.remote.api.apis.UsersApi = r.create(id.jejakamanah.data.remote.api.apis.UsersApi::class.java)
}
