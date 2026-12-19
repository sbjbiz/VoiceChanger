// libadb by Muntashir Al-Islam (GPL-3.0-or-later OR Apache-2.0), vendored as
// VoiceMagic and JemRec carry it. It pairs this phone with its own Wireless
// debugging and opens the shell that starts the voice engine.
plugins {
    id("com.android.library")
}

android {
    namespace = "io.github.muntashirakon.adb"

    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        lintConfig = file("lint.xml")
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.10.0")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.87")
    implementation("com.github.MuntashirAkon.spake2-java:spake2-android:2.2.1")
}
