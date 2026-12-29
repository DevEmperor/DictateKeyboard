# R8 is on since 6.6.0. Play checks the watch bundle against the same floor as the phone's (25 % of the DEX code
# optimised, with a deadline of February 2027), and an app that ships its libraries whole is far below it.
#
# The watch app looks no class up by name itself. The manifest's activity and services keep their names through
# the rules AAPT writes, play-services-wearable brings its own, and what is left is kotlinx.serialization. Its
# rules are the phone's, see app/proguard-rules.pro.

# Stack traces keep their line numbers, under one file name, so a crash report can be read back with the
# release's mapping.txt, which goes into the _Export archive beside the AAB.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# An error without a message is shown by its class name, as the last resort.
-keepnames class * extends java.lang.Throwable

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
