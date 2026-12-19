pluginManagement {
    repositories { google(); mavenCentral() }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository { maven { url = uri("https://jitpack.io") } }
            filter { includeGroup("com.github.MuntashirAkon.spake2-java") }
        }
    }
}

rootProject.name = "VoiceChanger"
include(":app")
include(":libadb")
