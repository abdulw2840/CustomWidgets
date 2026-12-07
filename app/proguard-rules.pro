# Preserve root service, AIDL bridge, and reflection targets in release builds
-keep class com.customwidgets.app.root.** { *; }
-keep interface com.customwidgets.app.root.** { *; }
-keep class com.topjohnwu.superuser.** { *; }
-keep class org.chickenhook.restrictionbypass.** { *; }
