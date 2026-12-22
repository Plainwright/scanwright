# ScanWright release rules. Compose and AndroidX ship their own; add app rules here when needed.

# Tesseract4Android's native code finds its Java classes, fields and methods by name (the library ships no rules of
# its own), so keep them as they are.
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
