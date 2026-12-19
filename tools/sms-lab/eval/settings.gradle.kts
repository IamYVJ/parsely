// Standalone build: runs the app's real parser on the JVM, without the Android SDK.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
rootProject.name = "sms-eval"
