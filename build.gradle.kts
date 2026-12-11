plugins {
    java
    id("com.diffplug.spotless") version "6.25.0"
}

group = "dev.souhi"
version = "0.1.0-SNAPSHOT"
description = "PowerNukkitX backend for Souhi player actions, permissions, world transitions and state synchronization"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

repositories {
    mavenCentral()
    maven("https://repo.powernukkitx.org/releases")
}

dependencies {
    compileOnly("org.powernukkitx:server:3.0.6-SNAPSHOT:all") {
        isTransitive = false
    }
    testImplementation("org.powernukkitx:server:3.0.6-SNAPSHOT:all") {
        isTransitive = false
    }
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(21)
    options.compilerArgs.add("-Xlint:all")
}

spotless {
    java {
        googleJavaFormat("1.24.0").aosp()
        target("src/**/*.java")
    }
}

tasks.check {
    dependsOn("spotlessCheck")
}

tasks.jar {
    archiveFileName.set("souhi-pnx.jar")
    manifest.attributes(
        mapOf(
            "Implementation-Title" to "SouhiPNX",
            "Implementation-Version" to project.version,
            "License" to "GPL-3.0-or-later",
            "PowerNukkitX-API" to "3.0.6"
        )
    )
}
