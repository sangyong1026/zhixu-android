# Keep kotlinx.serialization & Retrofit DTOs if minify is ever enabled
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-dontwarn org.bouncycastle.**
-dontwarn org.apache.commons.**
