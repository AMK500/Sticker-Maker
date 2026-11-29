# Proguard rules for Sticker Maker
-keep class com.amk.stickermaker.model.** { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}
