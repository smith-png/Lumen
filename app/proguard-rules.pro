# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# FFmpeg audio decoder: native code and media3 look these classes up by name.
-keep class androidx.media3.decoder.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# LumenPlaybackService recognises this media3 task by its class name.
-keep,allowshrinking class androidx.media3.session.AndroidAutoConnectionStateObserver* { *; }

# Keep line numbers in crash reports, without real file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# NetworkSwitch calls Shizuku.newProcess by name.
-keep class rikka.shizuku.Shizuku { *; }
