# The stored file and the backup are read by name, so the data classes keep their serializers.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kere.money.** { *** Companion; }
-keepclasseswithmembers class kere.money.** { kotlinx.serialization.KSerializer serializer(...); }

# No routine messages are written to the phone's log in a release build, by Kere or by the libraries it uses.
# Warnings and errors stay, so a fault can still be found.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
