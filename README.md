# jejak-amanah-mobile

Aplikasi Android Jejak Amanah: Kotlin + Jetpack Compose, MVVM + Clean Architecture, Hilt, Room (offline-first), WorkManager, Retrofit (client dari OpenAPI Generator). minSdk 26, compileSdk/targetSdk 37.

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest lintDebug
./scripts/sync-openapi.sh      # salin openapi.json dari backend + generate ulang client
```

- Alamat backend untuk debug diatur di `local.properties` → `api.baseUrl`. Emulator: `http://10.0.2.2:3000/`. HP fisik: `http://<IP-laptop-di-Wi-Fi>:3000/` (HP dan laptop di jaringan yang sama).
- APK rilis ditandatangani dengan `keystore.properties` lokal (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`, `api.baseUrl`). File itu dan file `.jks` **tidak pernah** masuk repo; simpan cadangan kunci di 2 tempat (NFR-SEC-09). Kunci hilang = pengguna harus uninstall untuk update.
- Panduan fitur: skill `jejak-amanah-fitur-android`.
