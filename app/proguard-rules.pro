# Citrus Go / JNI bridge & models
-keep class com.github.kr328.clash.core.** { *; }
-keep interface com.github.kr328.clash.core.** { *; }
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# App data models, brand & components
-keep class com.remontyash.relay.core.AppBrand { *; }
-keep class com.remontyash.relay.data.** { *; }
-keep class com.remontyash.relay.update.UpdateInstallReceiver { *; }
-keep class com.remontyash.relay.vpn.RelayVpnService { *; }
-keep class com.remontyash.relay.vpn.RelayTileService { *; }

# Keep AndroidViewModel(Application) constructors instantiated via reflection
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# kotlinx.serialization
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations
-keep,includedescriptorclasses class com.remontyash.relay.**$$serializer { *; }
-keepclassmembers class com.remontyash.relay.** {
    *** Companion;
}
-keepclassmembers class com.remontyash.relay.**$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}

# DataStore & OkHttp
-keep class androidx.datastore.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
