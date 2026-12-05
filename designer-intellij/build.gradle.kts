import groovy.xml.XmlSlurper
import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.20.1"
}
group = "de.neitzel.fxdesigner"
val reactorPom = providers.fileContents(layout.projectDirectory.file("../pom.xml")).asText
version = XmlSlurper().parseText(reactorPom.get()).getProperty("version").toString()
repositories {
    mavenLocal { content { includeGroup("de.neitzel.fxdesigner") } }
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}
java { sourceCompatibility = JavaVersion.VERSION_25; targetCompatibility = JavaVersion.VERSION_25 }
tasks.withType<JavaCompile>().configureEach { options.release.set(25) }
// The embedding gate and native-library verification are qualified on macOS.
require(System.getProperty("os.name").startsWith("Mac")) {
    "The IntelliJ designer plugin targets macOS. Build the standalone Maven module on other platforms."
}
val fxPlatform = when (System.getProperty("os.arch")) {
    "aarch64" -> "mac-aarch64"
    "x86_64", "amd64" -> "mac"
    else -> error("Unsupported macOS CPU architecture for the IntelliJ designer plugin")
}
val workerTools by configurations.creating { isTransitive = false }
dependencies {
    // Keep aligned with the Maven parent's compile-time-only processor.
    val lombok = "org.projectlombok:lombok:1.18.48"
    compileOnly(lombok)
    annotationProcessor(lombok)
    testCompileOnly(lombok)
    testAnnotationProcessor(lombok)
    implementation("de.neitzel.fxdesigner:designer-kit-ui:$version")
    intellijPlatform {
        local(providers.gradleProperty("ideaHome").orElse(providers.environmentVariable("IDEA_HOME")))
        testFramework(TestFrameworkType.Platform)
        bundledPlugin("com.intellij.problemsView")
    }
    // Maven platform profiles are not selected by Gradle: include the qualified macOS natives explicitly.
    listOf("base", "controls", "fxml", "graphics", "media", "swing", "web").forEach {
        implementation("org.openjfx:javafx-$it:27.0.1.1:$fxPlatform")
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("de.neitzel.fxdesigner:designer-core:$version:tests")
    listOf("target-tools", "contracts", "preview-api").forEach {
        workerTools("de.neitzel.fxdesigner:designer-$it:$version")
    }
}
intellijPlatform {
    pluginConfiguration {
        name = "Neitzel FX Designer"
        ideaVersion { sinceBuild = "263.7307.200"; untilBuild = "263.*" }
    }
    instrumentCode = false
}
tasks.test { useJUnit(); jvmArgs("-Djava.awt.headless=true") }
tasks.buildPlugin {
    from(workerTools) { into("tools") }
}

tasks.test {
    listOf("designer.workflow.fixtures", "designer.repository", "designer.target.java").forEach { key ->
        providers.systemProperty(key).orNull?.let { systemProperty(key, it) }
    }
}
