# Keep Shizuku UserService, AIDL interfaces, and Rikka Shizuku runtime
-keep class com.zenspace.focus.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# SoundLibrary discovers meditation tracks dynamically via R.raw::class.java.fields
-keep class com.zenspace.focus.R$raw {
    public static <fields>;
}

# Keep enums serialized by name or valueOf() into Room / DataStore / JSON
-keepclassmembers enum com.zenspace.focus.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
-keepclassmembers enum com.zenspace.focus.data.prefs.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
-keepclassmembers enum com.zenspace.focus.ui.theme.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}
-keepclassmembers enum com.zenspace.focus.ui.components.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    <fields>;
}

# Keep Room database, entities, and DAOs intact across migrations
-keep class com.zenspace.focus.data.local.** { *; }
