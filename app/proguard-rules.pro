# AetherX - aturan R8
# Nama class dan method diacak supaya APK lebih sulit dibaca dan dimodifikasi. Pakai mapping.txt dari
# app/build/outputs/mapping/release untuk membaca stack trace rilis.

# Keep JNI bridge classes/methods that are called from native code.
-keep class com.aether.x.core.monitor.RootSystemMonitor { *; }
-keep class com.aether.x.core.security.DeviceFingerprint { *; }
-keep class com.aether.x.core.security.LicenseVault { native <methods>; }
-keep class com.aether.x.core.monitor.RamMonitor { *; }

# Keep native method declarations so R8 does not remove/rename JNI entry points.
-keepclasseswithmembernames class * {
    native <methods>;
}

# ─────────────────────────────────────────────────────────────────────────
# Ditambahkan saat minifyEnabled/shrinkResources dinyalakan (sebelumnya
# false, APK release ~60MB tanpa shrink). Rules di atas (JNI)
# TIDAK diubah — hanya menambah keep-rules untuk dependency yang pakai
# refleksi, supaya shrinking tidak mematahkan Firebase/libsu/Unity Ads.
# ─────────────────────────────────────────────────────────────────────────

# Firebase (Firestore, Messaging) & Play Services Ads membawa consumer
# proguard rules sendiri lewat AAR-nya, jadi TIDAK perlu `-keep` seluruh
# package (rule lama `-keep class com.google.firebase.** { *; }` dan
# `com.google.android.gms.** { *; }` mencegah R8 membuang kode tak terpakai
# dan menggendutkan APK). Firestore tetap aman karena model data yang
# dipetakan lewat refleksi ada di com.aether.x.data (dikunci di bawah).
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# Model/data class yang dipetakan ke/dari Firestore butuh no-arg constructor
# & nama field tetap ada. Sesuaikan path package ini kalau model Firestore-mu
# tidak di com.aether.x.data.
-keepclassmembers class com.aether.x.data.** {
    public <init>();
    <fields>;
}

# libsu (root backend)
-keep class com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**

# Unity Ads
-keep class com.unity3d.ads.** { *; }
-keep class com.unity3d.services.** { *; }
-dontwarn com.unity3d.ads.**
-dontwarn com.unity3d.services.**

# DataStore Preferences
-keep class androidx.datastore.*.** { *; }

# Kotlin metadata umum (data class copy()/componentN(), enum valueOf/values()
# yang dipanggil dinamis di tempat lain)
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keep class kotlin.Metadata { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Satukan class yang diacak ke satu package dan sembunyikan nama file sumber.
-repackageclasses ''
-renamesourcefileattribute x
