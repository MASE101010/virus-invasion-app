# הגשר בין JavaScript ל-Kotlin: אסור לשנות את שמות המתודות
-keepattributes JavascriptInterface
-keepclassmembers class com.sapirproductions.virusinvasion.AppBridge {
    @android.webkit.JavascriptInterface <methods>;
}
