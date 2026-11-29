import org.gradle.api.publish.maven.MavenPublication

plugins {
    id("com.android.library")
    `maven-publish`
}

group = rootProject.group
version = rootProject.version

android {
    namespace = "com.qianji.sdk.android"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

val coreProjectPath = providers.gradleProperty("qianjiSdkCoreProjectPath").orElse(":").get()

dependencies {
    api(project(coreProjectPath))
}

publishing {
    repositories {
        maven {
            name = "sdkLocal"
            url = uri(rootProject.layout.buildDirectory.dir("repo"))
        }
    }
}

afterEvaluate {
    publishing.publications {
        create<MavenPublication>("android") {
            from(components["release"])
            artifactId = "qianji-sdk-android"
            pom {
                name.set("Qianji SDK Android")
                description.set("Android adapters for the independent Qianji SDK core.")
            }
        }
    }
}
