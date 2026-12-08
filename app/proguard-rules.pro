-keep class com.egaroucid.mobile.NativeEngine { *; }
-keepclassmembers class com.egaroucid.mobile.MainActivity$AndroidNativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
