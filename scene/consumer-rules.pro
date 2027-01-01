# Filament's builders hold a finalizer in a field that Java never reads. R8 removes such fields, and
# then the garbage collector can free the native builder while it is still in use, which crashes.
-keep class com.google.android.filament.** { *; }
