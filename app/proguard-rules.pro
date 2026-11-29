# Keep annotations and generic signatures needed by Firestore, Room, and Coroutines
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Firestore data models and enums intact during R8 minification
-keep class com.example.database.firestore.** { *; }
-keep class com.example.database.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }

# Keep enum values used by Room/Firestore/Settings
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Suppress benign annotation warnings from transitive Google/gRPC dependencies
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
