# MRT1 R8 rules (used by Gradle release builds and scripts/build-apk.sh)
-dontobfuscate
# custom views created from XML layouts
-keep class com.mrt.jarvis.dashboard.DashboardView { <init>(...); }
-keep class com.mrt.jarvis.diagnostics.DiagnosticsView { <init>(...); }
# activity-alias target + components (aapt also generates rules for manifest classes)
-keep class com.mrt.jarvis.MainActivity
-keep class com.mrt.jarvis.MrtApp
-keep class com.mrt.jarvis.BootReceiver
-keep class com.mrt.jarvis.RelaunchReceiver
# R.string fields are looked up by name for the pure renderers (UiText -> Resources.getIdentifier)
-keepclassmembers class com.mrt.jarvis.R$string { *; }
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlin.**
