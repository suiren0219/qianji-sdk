import org.gradle.api.publish.maven.MavenPublication

plugins {
    `java-library`
    `maven-publish`
}

group = "com.qianji.sdk"
version = "20261129"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    withSourcesJar()
    withJavadocJar()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

tasks.withType<Javadoc>().configureEach {
    options.encoding = "UTF-8"
}

val verifyCore by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Runs the dependency-free SDK self-tests."
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.qianji.sdk.SdkSelfTest")
}

// All tests use the JavaExec entry point; no external test framework is required.
tasks.test {
    enabled = false
}

tasks.check {
    dependsOn(verifyCore)
}

publishing {
    publications {
        create<MavenPublication>("core") {
            from(components["java"])
            artifactId = "qianji-sdk-core"
            pom {
                name.set("Qianji SDK Core")
                description.set("Independent Java data and automatic-recording APIs.")
            }
        }
    }
    repositories {
        maven {
            name = "sdkLocal"
            url = uri(layout.buildDirectory.dir("repo"))
        }
    }
}
