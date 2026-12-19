plugins {
    kotlin("jvm") version "2.0.21"
    application
}

kotlin {
    sourceSets["main"].kotlin.srcDirs(
        "src",
        // The app's parser, compiled as is. It uses no Android APIs.
        "../../../app/src/main/java/dev/parsely/app/parse",
    )
    // The app's parser tests, so they can run here without the Android SDK.
    sourceSets["test"].kotlin.srcDirs("../../../app/src/test/java/dev/parsely/app/parse")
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
