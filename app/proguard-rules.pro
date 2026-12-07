# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class app.fireplay.** {
    *** Companion;
}
-keepclasseswithmembers class app.fireplay.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.fireplay.**$$serializer { *; }

# WebView JS bridge
-keepclassmembers class app.fireplay.auth.LoginBridge {
    @android.webkit.JavascriptInterface <methods>;
}
