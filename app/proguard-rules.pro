# Obfuscation is on since 6.5.1. FlorisBoard switched it off ("Proguard exclusively for optimization"), and Play's
# DEX check counted that as 0 % obfuscation, below its 25 % floor, with a deadline of February 2027. What the app
# needs to keep its names is named below: JNI (sherpa-onnx, Bergamot, ONNX Runtime), the classes ML Kit finds by
# name, and kotlinx.serialization's lookups; nothing else looks a class up by name (checked 2026-12-02).
#
# Stack traces keep their line numbers, under one file name, so a crash report can be read back with the
# release's mapping.txt, which goes into the _Export archive beside the AAB.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Type-safe navigation finds an enum argument's class by its serial name, which is the class's source name
# (Class.forName in navigation's enum NavType). The first obfuscated build crashed at start on
# Routes.Settings.LanguagePackManager's LanguagePackManagerScreenAction ("Cannot find class with name …").
# Every enum of the app keeps its name, not only today's five route arguments, so that a route added later with
# an enum argument cannot bring the crash back; they are a few hundred of some ten thousand classes.
-keepnames enum dev.patrickgold.florisboard.**
-keepnames enum org.florisboard.**

# Keep `Companion` object fields of serializable classes.
# This avoids serializer lookup through `getDeclaredClasses` as done for named companion objects.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Keep `serializer()` on companion objects (both default and named) of serializable classes.
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep `INSTANCE.serializer()` of serializable objects.
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# @Serializable and @Polymorphic are used at runtime for polymorphic serialization.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# sherpa-onnx on-device STT (issue #104): the native library reads these Kotlin config fields and
# invokes their methods via JNI by name (e.g. GetFieldID "blankPenalty"). R8 shrinking otherwise
# drops the "unused" fields, causing NoSuchFieldError at runtime — keep the whole package intact.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# On-device translation (issue #424): libdictate_bergamot.so binds its JNI functions by the class's
# name (Java_dev_patrickgold_…_BergamotNative_*), so the class and its native methods keep their names.
-keep class dev.patrickgold.florisboard.dictate.translate.BergamotNative { *; }

# TinyASR on-device STT (issue #549): the same for libdictate_tinyasr.so.
-keep class dev.patrickgold.florisboard.dictate.provider.TinyAsrNative { *; }

# ONNX Runtime Java API for Smart Turn v3 (issue #191): the native JNI bridge (libonnxruntime4j_jni.so)
# looks up these classes, constructors and fields BY NAME via FindClass/GetMethodID/NewObject. If R8
# renames or removes them the lookup returns a null methodID and the run() call aborts the process with
# "JNI DETECTED ERROR: mid == null". Keep the whole ai.onnxruntime package (and don't warn on its
# optional providers) so release builds behave like debug.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# ML Kit text recognition (issue #390). Its components are discovered at runtime: the merged manifest
# lists ComponentRegistrar implementations as <meta-data> *values* on MlKitComponentDiscoveryService,
# and they are instantiated from those strings by name. AAPT writes keep rules for manifest components
# themselves, but not for names buried in their meta-data, and no ML Kit artifact ships a rule of its
# own — the only consumer rules in the entire dependency tree keep protobuf fields and native methods.
#
# What that cost: a release build where every scan answered "the photo could not be read", while debug
# worked. The debug DEX carries TextRegistrar, CommonComponentRegistrar and VisionCommonRegistrar; the
# minified one carries their names but not their definitions, so component discovery finds no recogniser.
#
# This is Firebase's own rule — ML Kit is built on the same component framework.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keepnames class com.google.firebase.components.ComponentRegistrar
