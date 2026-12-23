# kotlinx.serialization: pertahankan serializer model API hasil generate.
-keepclassmembers @kotlinx.serialization.Serializable class id.jejakamanah.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# ML Kit (scan QR kotak) memuat komponennya lewat refleksi (ComponentRegistrar dari manifest).
# Tanpa ini R8 mengganti nama/isi kelasnya dan BarcodeScanning.getClient() menghasilkan null → crash di APK rilis.
-keep class * implements com.google.firebase.components.ComponentRegistrar { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
