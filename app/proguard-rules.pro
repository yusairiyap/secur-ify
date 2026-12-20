# Release builds shrink and rename code (R8). tor-android's native library
# looks up TorService's fields (torConfiguration, torControlFd) and methods by
# name, but its package ships no keep rules, so R8 renamed them and Tor crashed
# the app as soon as it started. Keep everything Tor needs exactly as it is.
-keep class org.torproject.jni.** { *; }
-keep class net.freehaven.tor.control.** { *; }
-keepattributes Exceptions

# junrar logs through slf4j, which has no backend in the app.
-dontwarn org.slf4j.**
