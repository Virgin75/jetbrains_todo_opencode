plugins {
    id("java")
    id("org.jetbrains.intellij") version "1.17.4"
    id("org.jetbrains.kotlin.jvm") version "1.9.25"
}

group = "com.todomd"
version = "1.0.0"

repositories {
    mavenCentral()
}

intellij {
    pluginName.set("TODO.md Manager")
    version.set("2024.1")
    type.set("IC") // IntelliJ Community - works in PyCharm too
    plugins.set(listOf("org.jetbrains.plugins.terminal"))
}

kotlin {
    jvmToolchain(17)
}

tasks {
    patchPluginXml {
        sinceBuild.set("241")
        untilBuild.set("253.*")
    }

    buildSearchableOptions {
        enabled = false
    }
}
