# R8 rules for Hamgap.
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# Firestore maps our models by hand, but keep the field names safe anyway.
-keepclassmembers class online.hamgap.app.data.** { *; }
-keep class online.hamgap.app.data.ModelsKt { *; }

# Firebase / Play services pull in optional TLS stacks that are not used here.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.firebase.platforminfo.**
