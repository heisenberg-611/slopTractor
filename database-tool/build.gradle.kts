plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

// The tool compiles the app's own logic, so both always agree on the format and the features.
sourceSets.main {
    kotlin.srcDir("../app/src/main/java")
    kotlin.include("com/sloptractor/aifeed/logic/**", "DatabaseTool.kt")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

application {
    mainClass.set("DatabaseToolKt")
}

tasks.named<JavaExec>("run") {
    workingDir = rootDir
}
