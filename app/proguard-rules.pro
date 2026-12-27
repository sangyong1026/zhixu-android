# Keep kotlinx.serialization & Retrofit DTOs
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep class site.sangyong.zhixu.data.network.ZhixuApi { *; }
-keep class site.sangyong.zhixu.data.model.** { *; }
-keep class site.sangyong.zhixu.data.prefs.StoredCookie { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class **$$serializer {
    public static final **$$serializer INSTANCE;
    kotlinx.serialization.descriptors.SerialDescriptor getDescriptor();
}
-keepclassmembers class **$Companion {
    public kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Retrofit / OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# PDFBox-Android (only keep reflection-loaded packages)
-keep class com.tom_roush.pdfbox.android.** { *; }
-keep class com.tom_roush.pdfbox.contentstream.operator.** { *; }
-keep class com.tom_roush.pdfbox.pdmodel.font.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-dontwarn org.apache.commons.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# JLatexMath (uses XML/font/resource reflection)
-keep class ru.noties.jlatexmath.** { *; }
-keep class org.scilab.forge.jlatexmath.** { *; }
-dontwarn ru.noties.jlatexmath.**
-dontwarn org.scilab.forge.jlatexmath.**

# Jetpack PDF (isolated sandbox & service IPC)
-keep class androidx.pdf.** { *; }
-dontwarn androidx.pdf.**
