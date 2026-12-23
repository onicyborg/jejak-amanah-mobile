# kotlinx.serialization: pertahankan serializer model API hasil generate.
-keepclassmembers @kotlinx.serialization.Serializable class id.jejakamanah.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
