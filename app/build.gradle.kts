plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(kotlin("stdlib"))
    implementation("io.ktor:ktor-server-core:2.3.6")
    implementation("io.ktor:ktor-server-netty:2.3.6")
    implementation("io.ktor:ktor-server-websockets:2.3.6")
    // Windows API (SendInput など) の呼び出し
    implementation("net.java.dev.jna:jna-platform:5.14.0")
    runtimeOnly("org.slf4j:slf4j-nop:2.0.9")
}

testing {
    suites {
        val test by getting(JvmTestSuite::class) {
            useJUnitJupiter("5.11.1")
        }
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

application {
    mainClass.set("mova3d.MainKt")
    applicationName = "mova3d"
}

// ---- 配布用zip: Javaを同梱した Mova3D.exe とCADアドインをまとめる ----

val appVersion = providers.gradleProperty("mova3dVersion").get()
val packageRoot = layout.buildDirectory.dir("package")

val cleanPackage by tasks.registering(Delete::class) {
    delete(packageRoot) // jpackageは出力先が残っていると失敗する
}

val packageExe by tasks.registering(Exec::class) {
    description = "Javaを同梱した Mova3D.exe を作る (Windows専用)"
    dependsOn(tasks.installDist, cleanPackage)
    val jdk = javaToolchains.launcherFor(java.toolchain).get().metadata.installationPath
    commandLine(
        jdk.file("bin/jpackage.exe").asFile.path,
        "--type", "app-image",
        "--name", "Mova3D",
        "--app-version", appVersion,
        "--input", layout.buildDirectory.dir("install/mova3d/lib").get().asFile.path,
        "--main-jar", "app.jar",
        "--main-class", application.mainClass.get(),
        "--icon", rootProject.file("packaging/windows/mova3d.ico").path,
        "--win-console",
        "--dest", packageRoot.get().asFile.path,
    )
}

tasks.register<Zip>("windowsZip") {
    group = "distribution"
    description = "はじめての人がそのまま使える配布用zipを作る"
    dependsOn(packageExe)
    archiveFileName = "Mova3D-windows-$appVersion.zip"
    destinationDirectory = layout.buildDirectory.dir("release")
    into("Mova3D") {
        from(packageRoot.map { it.dir("Mova3D") })
        from(rootProject.file("packaging/windows")) { include("*.bat", "*.txt") }
        from(rootProject.files("LICENSE", "THIRD_PARTY.md"))
        into("licenses") { from(rootProject.file("packaging/licenses")) }
        into("plugins") {
            from(rootProject.file("plugins")) { exclude("tests", "**/__pycache__") }
        }
    }
}
