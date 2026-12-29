# Add project-specific R8 rules here. Media3 and Coil ship their own consumer rules.

# JNA finds these by name (Discord).
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.Library { *; }
-keep class * implements com.sun.jna.Callback { *; }
-keep class * extends com.sun.jna.Structure { *; }
-dontwarn java.awt.**

