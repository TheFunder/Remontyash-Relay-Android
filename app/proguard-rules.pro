-keep class com.github.kr328.clash.core.bridge.** { *; }
-keep interface com.github.kr328.clash.core.bridge.** { *; }
-keep class com.github.kr328.clash.core.model.** { *; }
-keep class com.remontyash.relay.data.** { *; }
-keep class com.remontyash.relay.update.UpdateInstallReceiver { *; }
-keep class com.remontyash.relay.vpn.RelayVpnService { *; }
-keep class com.remontyash.relay.vpn.RelayTileService { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
