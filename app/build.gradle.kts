plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Only the bundled Reader View WebExtension is needed by our direct GeckoView host.
val readerArchive by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
val readerOutput = layout.buildDirectory.dir("generated/reader")
val extractReader by tasks.registering(Sync::class) {
    from(readerArchive.elements.map { files -> files.map { zipTree(it.asFile) } })
    include("assets/extensions/readerview/**")
    into(readerOutput)
}
tasks.named("preBuild") { dependsOn(extractReader) }

// Preserve the original development client. Distributors can supply their registered client ID.
val fxaClient = providers.gradleProperty("horizon.fxaClientId").orElse("a2270f727f45f648").get()
require(fxaClient.matches(Regex("[A-Za-z0-9_-]+"))) { "Invalid horizon.fxaClientId" }

android {
    sourceSets.getByName("main").assets.directories.add(readerOutput.get().dir("assets").asFile.path)
    namespace = "top.lanrhyme.horizon"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "top.lanrhyme.horizon"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.6.3"
        buildConfigField("String", "FXA_CLIENT_ID", "\"$fxaClient\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("io.github.reverienook:revo-ui:0.1.1")
    implementation("dev.chrisbanes.haze:haze:1.7.2")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended-android:1.7.8")
    implementation("org.mozilla.geckoview:geckoview-omni:157.0.20261005135250")
    val components = "157.0"
    readerArchive("org.mozilla.components:feature-readerview:$components@aar")
    listOf(
        "service-firefox-accounts", "browser-storage-sync", "service-sync-logins",
        "support-appservices", "lib-fetch-httpurlconnection", "lib-dataprotect",
        "concept-base", "concept-toolbar", "concept-sync", "concept-storage"
    ).forEach { module ->
        implementation("org.mozilla.components:$module:$components") {
            // GeckoView already provides the native Glean library.
            exclude(group = "org.mozilla.telemetry", module = "glean-native")
        }
    }
    implementation("androidx.lifecycle:lifecycle-process:2.11.0")
    implementation("org.mozilla.appservices:places:157.0.1") { exclude(group = "org.mozilla.telemetry", module = "glean-native") }
    testImplementation("junit:junit:4.13.2")
}
