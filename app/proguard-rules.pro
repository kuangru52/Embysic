# ===== R8 / ProGuard 规则 =====

# 保留行号，崩溃栈可读（release 也能定位问题）
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,Exceptions,InnerClasses,EnclosingMethod,*Annotation*

# --- Gson 反序列化的数据类 ---
# 字段名就是 JSON 的 key，混淆后接口会直接解析失败。
-keepclassmembers class com.kuangru52.embysic.** {
    <fields>;
}
-keepclassmembers,allowobfuscation class com.kuangru52.embysic.**$$* { *; }

# Gson 自身泛型信息
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# --- Retrofit / OkHttp ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn javax.annotation.**
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

# --- Media3 播放服务由系统绑定，类名不可改 ---
-keep class com.kuangru52.embysic.PlaybackService { *; }

# --- Compose ---
-dontwarn androidx.compose.**

# 保留枚举 values/valueOf（Gson 解析枚举时走反射）
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
