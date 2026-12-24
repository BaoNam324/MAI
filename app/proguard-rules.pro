# MAI — quy tắc R8/ProGuard cho bản release (isMinifyEnabled = true).
# Mục tiêu: 1 file APK chạy được ngay, không mất serializer của kotlinx.serialization
# cũng như không làm hỏng Room (Local Action Cache).

# --- kotlinx.serialization: giữ model + serializer của hợp đồng lõi ---
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature
-keep,allowobfuscation,allowshrinking class kotlinx.serialization.KSerializer
-keep,allowobfuscation,allowshrinking class com.mai.agent.ai.schema.** { *; }
-keepclassmembers class com.mai.agent.ai.schema.** { *; }

# --- Room (Local Action Cache): giữ entity, DAO và lớp database đã sinh ---
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-dontwarn androidx.room.paging.**

# --- WebView DOM bridge: các hàm được gọi từ JS theo tên ---
-keepclassmembers class com.mai.agent.ai.web.** {
    @android.webkit.JavascriptInterface <methods>;
}

# --- Cho phép stack trace đọc được khi báo lỗi, không cần file mapping riêng ---
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
