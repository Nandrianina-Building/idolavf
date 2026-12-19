# Règles R8 (utiles si isMinifyEnabled passe à true)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class com.idola.game.**$$serializer { *; }
-keepclassmembers class com.idola.game.** { *** Companion; }
-keepclasseswithmembers class com.idola.game.** { kotlinx.serialization.KSerializer serializer(...); }
-dontwarn java.lang.management.**
-dontwarn org.slf4j.**
-dontwarn io.netty.**
