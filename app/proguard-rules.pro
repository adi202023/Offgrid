# R8 shrinks the libraries (Compose, CameraX, ML Kit...) down to what the app uses.
# Native code reaches these classes by name through JNI, so they must keep their names and members.

# sherpa-onnx (offline speech in and out): its JNI library reads config fields by name
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Tesseract / Leptonica (Kannada text reading): JNI callbacks and fields
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# The app's own code is small; keep it whole so nothing that is looked up by name breaks
-keep class com.novarise.offgridstudio.** { *; }

-keepclasseswithmembernames,includedescriptorclasses class * { native <methods>; }
-dontwarn com.k2fsa.sherpa.onnx.**
-dontwarn com.googlecode.**
