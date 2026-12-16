# ===== R8 / ProGuard 规则 =====

# 保留行号，崩溃栈可读（release 也能定位问题）
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,Exceptions,InnerClasses,EnclosingMethod,*Annotation*

# --- Gson 反序列化的数据类 ---
# 字段名就是 JSON 的 key，混淆后接口会直接解析失败。
# --- JSON 数据类：Gson 靠字段名反射，必须整类保留（-keepclassmembers 在 R8 全量模式下挡不住字段裁剪）---
-keep class com.kuangru52.embysic.EmbyItem { *; }
-keep class com.kuangru52.embysic.EmbyItemsResponse { *; }
-keep class com.kuangru52.embysic.UserData { *; }
-keep class com.kuangru52.embysic.MediaSource { *; }
-keep class com.kuangru52.embysic.MediaStream { *; }
-keep class com.kuangru52.embysic.ArtistItem { *; }
-keep class com.kuangru52.embysic.SearchHint { *; }
-keep class com.kuangru52.embysic.SearchHintsResponse { *; }
-keep class com.kuangru52.embysic.AuthenticateRequest { *; }
-keep class com.kuangru52.embysic.AuthenticateResponse { *; }
-keep class com.kuangru52.embysic.EmbyUser { *; }
-keep class com.kuangru52.embysic.PlaybackProgressInfo { *; }
-keep class com.kuangru52.embysic.PlaybackReportInfo { *; }
-keep class com.kuangru52.embysic.LyricTrackEventsResponse { *; }
-keep class com.kuangru52.embysic.TrackEvent { *; }
-keep class com.kuangru52.embysic.ConfirmRequest { *; }
-keep class com.kuangru52.embysic.CueSheet { *; }
-keep class com.kuangru52.embysic.CueTrack { *; }
-keep class com.kuangru52.embysic.NeteaseSong { *; }
-keep class com.kuangru52.embysic.NeteaseLrc { *; }
-keep class com.kuangru52.embysic.NeteaseLyricResponse { *; }
-keep class com.kuangru52.embysic.NeteaseSearchResponse { *; }
-keep class com.kuangru52.embysic.NeteaseSearchResult { *; }
-keep class com.kuangru52.embysic.NeteaseSearchSong { *; }
-keep class com.kuangru52.embysic.NeteaseSongDetailResponse { *; }
-keep class com.kuangru52.embysic.NeteaseAlbum { *; }
-keep class com.kuangru52.embysic.NeteaseArtist { *; }
-keep class com.kuangru52.embysic.DiscogsResult { *; }
-keep class com.kuangru52.embysic.DiscogsSearchResponse { *; }
-keep class com.kuangru52.embysic.GithubRelease { *; }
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
