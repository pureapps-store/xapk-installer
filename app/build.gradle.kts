import java.net.URI
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlinx.serialization)
}

val brand = Properties().apply {
    rootProject.file("brand.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}
fun Properties.value(key: String): String = getProperty(key).orEmpty().trim()

val productName = brand.value("appName").ifBlank { "PureApps APK Installer" }
val productId = brand.value("applicationId").ifBlank { "com.pureapps.installer" }
val sharedAnalyticsSite = "pureapps.com"
val releaseAnalyticsSite = brand.getProperty("plausibleSite", sharedAnalyticsSite).trim()
val testAnalyticsSite = providers.gradleProperty("plausibleTestSite").orElse("").get()

fun analyticsEndpoint(origin: String): String {
    val uri = URI(origin)
    require(uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
        uri.rawPath.orEmpty() in listOf("", "/") && uri.query == null && uri.fragment == null &&
        uri.port in -1..65535 && uri.port != 0) { "Plausible requires an HTTPS origin, e.g. https://plausible.io" }
    val host = uri.host.lowercase().removeSuffix(".")
    val port = if (uri.port in listOf(-1, 443)) "" else ":${uri.port}"
    return "https://$host$port/api/event"
}

for (site in listOf(testAnalyticsSite, releaseAnalyticsSite)) {
    require(site.isEmpty() || (site.length <= 253 && site.split('.').all {
        it.matches(Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"))
    })) { "Use the DNS-style site identifier registered in Plausible." }
}
val releaseAnalyticsEndpoint = analyticsEndpoint(brand.value("plausibleOrigin").ifBlank { "https://analytics.softsynk.com" })
val testAnalyticsEndpoint = analyticsEndpoint(
    providers.gradleProperty("plausibleTestOrigin").orNull.orEmpty().trim().ifBlank { "https://plausible.io" }
)
require(testAnalyticsSite.isEmpty() || listOf(sharedAnalyticsSite, releaseAnalyticsSite).none {
    it.equals(testAnalyticsSite, ignoreCase = true)
}) {
    "Use a separate Plausible site for test builds."
}

tasks.register("printReleaseAnalyticsMode") {
    description = "Print the expected release manifest analytics mode for artifact verification."
    doLast { println(if (releaseAnalyticsSite.isEmpty()) "off" else "on") }
}
val uploadPropertiesFile = providers.environmentVariable("INSTALLER_KEY_PROPERTIES_FILE")
    .map { rootProject.file(it) }
    .getOrElse(rootProject.file("key.properties"))
val upload = Properties().apply {
    uploadPropertiesFile.takeIf { it.isFile }?.inputStream()?.use(::load)
}
val uploadStore = upload.value("storeFile").takeIf(String::isNotBlank)?.let(rootProject::file)
val signingConfigured = uploadStore?.isFile == true &&
    listOf("storePassword", "keyAlias", "keyPassword").all { upload.value(it).isNotEmpty() }

fun realHost(host: String?): Boolean {
    val name = host.orEmpty().lowercase().removeSuffix(".")
    return '.' in name && !name.matches(Regex("[.0-9]+")) &&
        !name.endsWith(".invalid") && !name.endsWith(".example") &&
        !name.endsWith(".test") && !name.endsWith(".local") &&
        listOf("example.com", "example.net", "example.org", "localhost").none {
            name == it || name.endsWith(".$it")
        }
}

fun approvedHttps(raw: String): Boolean = runCatching { URI(raw) }.getOrNull()?.let {
    it.scheme.equals("https", ignoreCase = true) && it.userInfo == null && realHost(it.host)
} == true

val validateReleaseConfiguration = tasks.register("validateReleaseConfiguration") {
    group = "verification"
    description = "Verify owner-provided identity and signing configuration for release builds."
    doLast {
        val problems = buildList {
            val appIdPattern = Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+")
            if (brand.value("applicationId").isBlank() || !productId.matches(appIdPattern) || productId.startsWith("com.example.") ||
                productId == "app.pwhs.universalinstaller" || productId.endsWith(".debug") || productId.endsWith(".qa")
            ) add("Set the permanent, owner-approved applicationId in brand.properties.")
            if (brand.value("appName").length !in 1..30) add("Set the approved appName (1–30 characters).")
            if (brand.value("publisher").isBlank() || brand.value("publisher").equals("YOUR_COMPANY", true)) {
                add("Set the verified publisher.")
            }
            val code = brand.value("versionCode").toIntOrNull()
            if (code == null || code !in 1..2_100_000_000) add("Set a valid, increasing release versionCode.")
            val version = brand.value("versionName")
            if (version.isBlank() || version.contains("dev", ignoreCase = true)) add("Set the approved release versionName.")
            if (!approvedHttps(brand.value("privacyUrl"))) add("Set the public HTTPS privacy policy URL.")
            if (!approvedHttps(brand.value("sourceUrl"))) add("Set the public HTTPS corresponding source URL.")
            val email = brand.value("supportEmail")
            if (!email.matches(Regex("[^@\\s]+@[^@\\s]+")) || !realHost(email.substringAfter('@', ""))) {
                add("Set a monitored supportEmail.")
            }
            if (!signingConfigured || upload.value("keyAlias").equals("androiddebugkey", true) ||
                uploadStore?.name.equals("debug.keystore", true)
            ) {
                add("Configure an owner-controlled upload/release key through INSTALLER_KEY_PROPERTIES_FILE or local key.properties.")
            } else {
                val certificate = runCatching {
                    val store = KeyStore.getInstance(uploadStore, upload.getProperty("storePassword").toCharArray())
                    val alias = upload.value("keyAlias")
                    check(store.getKey(alias, upload.getProperty("keyPassword").toCharArray()) is PrivateKey)
                    store.getCertificate(alias) as? X509Certificate
                }.getOrNull()
                when {
                    certificate == null -> add("Verify the release keystore password, key alias and key password.")
                    certificate.subjectX500Principal.name.contains("CN=Android Debug", ignoreCase = true) ->
                        add("The configured release certificate is an Android debug certificate.")
                }
            }
        }
        check(problems.isEmpty()) { problems.joinToString("\n", prefix = "Release configuration is incomplete.\n") }
    }
}

android {
    namespace = "app.pwhs.universalinstaller"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = 0
        }
    }
    androidResources {
        localeFilters += setOf("en", "ar")
        generateLocaleConfig = true
    }
    defaultConfig {
        applicationId = productId
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = brand.value("versionCode").toIntOrNull()?.takeIf { it > 0 } ?: 136
        versionName = brand.value("versionName").ifBlank { "1.3.6" }
        resValue("string", "app_name", productName)
        resValue("string", "product_name", productName)
        resValue("string", "product_privacy_url", brand.getProperty("privacyUrl", ""))
        resValue("string", "product_source_url", brand.getProperty("sourceUrl", ""))
        resValue("string", "product_support_email", brand.getProperty("supportEmail", ""))
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (signingConfigured) create("ownerRelease") {
            storeFile = uploadStore
            storePassword = upload.getProperty("storePassword")
            keyAlias = upload.value("keyAlias")
            keyPassword = upload.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug {
            resValue("string", "product_privacy_url", brand.value("privacyUrl").ifBlank { "https://pureapps.com/privacy/" })
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "$productName (Dev)")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingConfigured) signingConfig = signingConfigs.getByName("ownerRelease")
        }
        create("direct") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
        }
        create("qa") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".qa"
            versionNameSuffix = "-qa"
            resValue("string", "app_name", "$productName (QA)")
        }
        configureEach {
            val isProduction = name == "release"
            val deviceAccess = name in setOf("debug", "qa", "direct", "release")
            val site = if (isProduction) releaseAnalyticsSite else testAnalyticsSite
            val endpoint = if (isProduction) releaseAnalyticsEndpoint else testAnalyticsEndpoint
            buildConfigField("boolean", "DEVICE_PACKAGE_ACCESS", deviceAccess.toString())
            buildConfigField("String", "PLAUSIBLE_SITE", "\"$site\"")
            buildConfigField("String", "PLAUSIBLE_ENDPOINT", "\"$endpoint\"")
            val overlay = when {
                deviceAccess && site.isNotEmpty() -> "deviceAccessWithAnalytics"
                deviceAccess -> "deviceAccess"
                site.isNotEmpty() -> "analytics"
                else -> null
            }
            if (overlay != null) android.sourceSets.getByName(name).manifest.srcFile("src/$overlay/AndroidManifest.xml")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

androidComponents {
    beforeVariants { variant ->
        if (variant.buildType in setOf("release", "direct")) {
            variant.minSdk = libs.versions.releaseMinSdk.get().toInt()
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}

tasks.matching { it.name in setOf("preReleaseBuild", "preDirectBuild") }.configureEach {
    dependsOn(validateReleaseConfiguration)
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.ui.test.junit4)
}
