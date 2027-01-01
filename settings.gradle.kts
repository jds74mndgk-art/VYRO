pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

rootProject.name = "My Application"
include(":app")
include(":baselineprofile")

// The FFmpeg decoder module needs local FFmpeg sources, and Android Studio configures the CMake build of every included
// module. Include it only when it is switched on, with the same switch as app/build.gradle.kts.
val localProperties = java.util.Properties().apply {
    val file = rootDir.resolve("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val useLocalFfmpegDecoder = (
    providers.gradleProperty("useLocalFfmpegDecoder").orNull
        ?: providers.environmentVariable("USE_LOCAL_FFMPEG_DECODER").orNull
        ?: localProperties.getProperty("USE_LOCAL_FFMPEG_DECODER")
    )?.lowercase() in setOf("true", "1", "yes")
if (useLocalFfmpegDecoder) include(":ffmpeg-decoder-downmix")
