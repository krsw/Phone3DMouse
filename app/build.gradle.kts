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
    mainClass.set("phone3dmouse.MainKt")
    applicationName = "phone3dmouse"
}

// ---- 配布用zip: Javaを同梱した Phone3DMouse.exe とCADアドインをまとめる ----

val appVersion = providers.gradleProperty("phone3dmouseVersion").get()
val packageRoot = layout.buildDirectory.dir("package")

val cleanPackage by tasks.registering(Delete::class) {
    delete(packageRoot) // jpackageは出力先が残っていると失敗する
}

val packageExe by tasks.registering(Exec::class) {
    description = "Javaを同梱した Phone3DMouse.exe を作る (Windows専用)"
    dependsOn(tasks.installDist, cleanPackage)
    val jdk = javaToolchains.launcherFor(java.toolchain).get().metadata.installationPath
    commandLine(
        jdk.file("bin/jpackage.exe").asFile.path,
        "--type", "app-image",
        "--name", "Phone3DMouse",
        "--app-version", appVersion,
        "--input", layout.buildDirectory.dir("install/phone3dmouse/lib").get().asFile.path,
        "--main-jar", "app.jar",
        "--main-class", application.mainClass.get(),
        "--icon", rootProject.file("packaging/windows/phone3dmouse.ico").path,
        "--win-console",
        "--dest", packageRoot.get().asFile.path,
    )
}

tasks.register<Zip>("windowsZip") {
    group = "distribution"
    description = "はじめての人がそのまま使える配布用zipを作る"
    dependsOn(packageExe)
    archiveFileName = "Phone3DMouse-windows-$appVersion.zip"
    destinationDirectory = layout.buildDirectory.dir("release")
    into("Phone3DMouse") {
        from(packageRoot.map { it.dir("Phone3DMouse") })
        from(rootProject.file("packaging/windows")) { include("*.bat", "*.txt") }
        from(rootProject.files("LICENSE", "THIRD_PARTY.md"))
        into("licenses") { from(rootProject.file("packaging/licenses")) }
        into("plugins") {
            from(rootProject.file("plugins")) { exclude("tests", "**/__pycache__") }
        }
    }
}
