import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.sbjbiz.voicechanger"

    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.sbjbiz.voicechanger"
        minSdk = 31
        targetSdk = 36
        versionCode = (property("vcVersionCode") as String).toInt()
        versionName = property("vcVersionName") as String
    }

    // The release key comes from CI secrets (see .github/workflows/release.yml).
    // Without one the build still runs, unsigned, so errors show either way.
    val keystorePath: String? = System.getenv("VC_KEYSTORE")
    val signingReady = !keystorePath.isNullOrBlank() && file(keystorePath).exists()

    signingConfigs {
        if (signingReady) create("release") {
            storeFile = file(keystorePath!!)
            storePassword = System.getenv("VC_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("VC_KEY_ALIAS") ?: "voicemagic"
            keyPassword = System.getenv("VC_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (signingReady) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        jniLibs {
            // Phones are ARM; Conscrypt's x86 copies only serve emulators.
            excludes += listOf("**/x86/**", "**/x86_64/**")
        }
        resources {
            excludes += listOf(
                "org/bouncycastle/pqc/**",
                "org/bouncycastle/x509/CertPathReviewerMessages*",
                "org/bouncycastle/pkix/CertPathReviewerMessages*",
            )
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":libadb"))
    implementation("org.bouncycastle:bcprov-jdk15to18:1.87")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.87")
    implementation("org.conscrypt:conscrypt-android:2.10.0")

    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
}

// The voice engine runs as the shell user, outside the app, so it is not a
// Gradle module: engine/build.sh compiles it with javac and d8 into a jar
// that ships as an asset, and the app copies it to /data/local/tmp at start.
val engineDir = rootProject.file("engine")
val engineJar = File(engineDir, "voicechanger-engine.jar")

val buildEngine = tasks.register<Exec>("buildEngine") {
    description = "Compiles the voice engine to a classes.dex jar"
    workingDir = engineDir
    commandLine("./build.sh")
    inputs.dir(File(engineDir, "src"))
    inputs.file(File(engineDir, "build.sh"))
    outputs.file(engineJar)
}

val copyEngine = tasks.register<Copy>("copyEngine") {
    dependsOn(buildEngine)
    from(engineJar)
    into(layout.projectDirectory.dir("src/main/assets"))
}

tasks.named("preBuild") { dependsOn(copyEngine) }
