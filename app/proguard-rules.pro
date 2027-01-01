# The stored file and the backup are read by name, so the data classes keep their serializers.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kere.money.** { *** Companion; }
-keepclasseswithmembers class kere.money.** { kotlinx.serialization.KSerializer serializer(...); }
