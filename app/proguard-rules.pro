# Add project-specific R8 rules here. Media3 and Coil ship their own consumer rules.

# JNA finds these by name (Discord).
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keep class * extends com.sun.jna.Structure { *; }
-dontwarn java.awt.**


# The widgets' libraries make these by name, with the empty constructor. Their own rules keep only
# the class, and R8 then removes the constructor: the app crashes before it opens.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
