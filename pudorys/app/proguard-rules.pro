# ARCore si přináší vlastní pravidla. Mapa (WebView) volá aplikaci přes JavaScript:
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
