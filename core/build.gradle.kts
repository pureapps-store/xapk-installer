import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.commons.ClassRemapper
import org.objectweb.asm.commons.Remapper
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.pwhs.core"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = 0
        }
    }
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}

// Keep the pinned verifier's signature checks intact on Android 5.1. The two ASN.1
// types use non-inherited annotations, so getAnnotation is equivalent here and
// available on Lollipop. ParameterizedType.toString also supplies the generic
// type name used by the parser. This changes only these reflection call sites.
val apkSigOriginal by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
val compatibleApkSig = tasks.register("compatibleApkSig") {
    val patched = layout.buildDirectory.file("compat/apksig.jar")
    inputs.files(apkSigOriginal)
    outputs.file(patched)
    doLast {
        val output = patched.get().asFile
        output.parentFile.mkdirs()
        var replacements = 0
        var typeNameReplacements = 0
        ZipFile(apkSigOriginal.singleFile).use { source ->
            ZipOutputStream(output.outputStream()).use { destination ->
                source.entries().asSequence().forEach { entry ->
                    destination.putNextEntry(ZipEntry(entry.name))
                    val bytes = source.getInputStream(entry).use { it.readBytes() }
                    val eligible = entry.name.endsWith(".class") &&
                        (entry.name.startsWith("com/android/apksig/internal/asn1/Asn1BerParser") ||
                            entry.name.startsWith("com/android/apksig/internal/asn1/Asn1DerEncoder"))
                    val usesBase64 = entry.name.endsWith(".class") && (
                        entry.name.startsWith("com/android/apksig/internal/apk/v1/V1Scheme") ||
                            entry.name == "com/android/apksig/internal/util/X509CertificateUtils.class")
                    if (eligible || usesBase64) {
                        val reader = ClassReader(bytes)
                        val writer = ClassWriter(reader, 0)
                        val remapper = ClassRemapper(writer, object : Remapper() {
                            override fun map(internalName: String): String =
                                if (internalName == "java/util/Base64" || internalName.startsWith("java/util/Base64$")) {
                                    internalName.replace("java/util/Base64", "app/pwhs/core/install/CompatibleBase64")
                                } else internalName
                        })
                        reader.accept(object : ClassVisitor(Opcodes.ASM9, remapper) {
                            override fun visitMethod(access: Int, name: String, descriptor: String,
                                signature: String?, exceptions: Array<out String>?): MethodVisitor {
                                val method = super.visitMethod(access, name, descriptor, signature, exceptions)
                                return object : MethodVisitor(Opcodes.ASM9, method) {
                                    override fun visitMethodInsn(opcode: Int, owner: String, name: String,
                                        descriptor: String, isInterface: Boolean) {
                                        val replace = name == "getDeclaredAnnotation" &&
                                            owner in setOf("java/lang/Class", "java/lang/reflect/Field") &&
                                            descriptor == "(Ljava/lang/Class;)Ljava/lang/annotation/Annotation;"
                                        if (replace) replacements++
                                        val replaceTypeName = owner == "java/lang/reflect/Type" &&
                                            name == "getTypeName" && descriptor == "()Ljava/lang/String;"
                                        if (replaceTypeName) {
                                            typeNameReplacements++
                                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/Object",
                                                "toString", descriptor, false)
                                        } else {
                                            super.visitMethodInsn(opcode, owner,
                                                if (replace) "getAnnotation" else name, descriptor, isInterface)
                                        }
                                    }
                                }
                            }
                        }, 0)
                        destination.write(writer.toByteArray())
                    } else destination.write(bytes)
                    destination.closeEntry()
                }
            }
        }
        check(replacements == 8 && typeNameReplacements == 1) {
            "Unexpected APK verifier reflection call counts: $replacements, $typeNameReplacements"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.material3)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.window)
    api(libs.androidx.material3.window.size)
    api(libs.ackpine.core)
    api(libs.ackpine.ktx)
    api(libs.ackpine.splits) {
        exclude(group = "com.android.tools.build", module = "apksig")
    }
    api(libs.ackpine.splits.ktx) {
        exclude(group = "com.android.tools.build", module = "apksig")
    }
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.ackpine.compress)
    apkSigOriginal(libs.android.apksig)
    implementation(files(compatibleApkSig))
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
