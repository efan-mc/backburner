plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("com.github.node-gradle.node") version "7.1.0"
}

// The node plugin adds a project repository for Node downloads, which makes Gradle skip the ones in settings
repositories {
    mavenCentral()
}

group = "com.efang"
version = "1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencies {
    val bom = platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES)
    implementation(bom)
    developmentOnly(bom)
    implementation(project(":core"))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    developmentOnly("org.springframework.boot:spring-boot-docker-compose")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

// One jar in build/libs for the Dockerfile, not app.jar and app-plain.jar
tasks.jar {
    enabled = false
}

tasks.bootJar {
    archiveFileName = "app.jar"
}

// The React page lives in web/ and ships inside the jar. Node is downloaded, so a JDK is all a build needs
node {
    download = true
    version = "24.22.3"
    nodeProjectDir = rootProject.file("web")
    npmInstallCommand = "ci"
}

val buildWeb by tasks.registering(com.github.gradle.node.npm.task.NpmTask::class) {
    dependsOn(tasks.npmInstall)
    args = listOf("run", "build")
    inputs.dir(rootProject.file("web/src"))
    inputs.files(rootProject.files("web/package-lock.json", "web/index.html", "web/vite.config.ts",
            "web/tsconfig.json", "web/tsconfig.app.json", "web/tsconfig.node.json"))
    inputs.dir(rootProject.file("web/public"))
    outputs.dir(rootProject.file("web/dist"))
}

// Front-end unit tests, typecheck and lint run with the rest of `./gradlew check`
val testWeb by tasks.registering(com.github.gradle.node.npm.task.NpmTask::class) {
    dependsOn(tasks.npmInstall)
    args = listOf("test")
}
val lintWeb by tasks.registering(com.github.gradle.node.npm.task.NpmTask::class) {
    dependsOn(tasks.npmInstall)
    args = listOf("run", "lint")
}

tasks.check {
    dependsOn(testWeb, lintWeb)
}

tasks.processResources {
    from(buildWeb) {
        into("static")
    }
}
