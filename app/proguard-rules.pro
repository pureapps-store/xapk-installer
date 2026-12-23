# Ackpine 0.25.4 stores install failures with Java serialization. Its base class
# derives its serialVersionUID from its class signature, including interfaces.
-keep,includedescriptorclasses class ru.solrudev.ackpine.installer.InstallFailure { *; }
-keep interface ru.solrudev.ackpine.session.Failure

# APK v1 verification reads ASN.1 containers and their generic element types
# reflectively. Keep the annotated structure and names when shrinking for API 22.
-keepattributes RuntimeVisibleAnnotations,Signature,InnerClasses,EnclosingMethod
-keep @interface com.android.apksig.internal.asn1.Asn1Class { *; }
-keep @interface com.android.apksig.internal.asn1.Asn1Field { *; }
-keep @com.android.apksig.internal.asn1.Asn1Class class * { *; }
