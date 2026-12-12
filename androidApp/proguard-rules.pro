# Ktor, kotlinx-serialization, Koin and Compose ship their own R8 rules in their jars/AARs.

# Ktor references JVM-only classes (e.g. java.lang.management for its debug detector) that
# don't exist on Android.
-dontwarn java.lang.management.**
-dontwarn org.slf4j.impl.StaticLoggerBinder
