plugins {
    kotlin("jvm") version "2.0.21"
    application
}

kotlin {
    sourceSets["main"].kotlin.apply {
        srcDirs(
            "src",
            // The app's parser and tagging rules, compiled as is. They use no Android APIs.
            "../../../app/src/main/java/dev/parsely/app/parse",
            "../../../app/src/main/java/dev/parsely/app/data",
        )
        // The rest of data/ is Android storage.
        exclude("**/TagStore.kt", "**/SmsRepository.kt")
    }
    // The app's plain Kotlin tests, so they can run here without the Android SDK.
    sourceSets["test"].kotlin.srcDirs(
        "../../../app/src/test/java/dev/parsely/app/parse",
        "../../../app/src/test/java/dev/parsely/app/data",
    )
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

application {
    mainClass.set("dev.parsely.eval.EvalKt")
}

tasks.named<JavaExec>("run") {
    workingDir = projectDir
}
