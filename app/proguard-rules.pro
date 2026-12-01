# Project-specific R8 rules. kotlinx.serialization is used only through JsonElement, so no keep rules are needed.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
