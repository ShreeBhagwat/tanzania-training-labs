// Backend teaching lab: IoT/SCADA telemetry API for the Tanzania one-day training.
// Build:  ./gradlew build      Run:  ./gradlew bootRun
plugins {
    java
    id("org.springframework.boot") version "3.5.16"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "tz.training"
version = "0.1.0"

// We compile with `--release 21` instead of a Gradle toolchain, so the lab builds with ANY
// installed JDK >= 21 (the trainer's machine has JDK 24; trainee laptops often have 21)
// and never tries to download a JDK on a slow venue network.
java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.compilerArgs.add("-parameters")
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")
    // Resource server brings Nimbus JOSE+JWT: we use it both to SIGN (login) and VERIFY (every request) HS256 tokens.
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    runtimeOnly("org.postgresql:postgresql")
    runtimeOnly("com.h2database:h2") // default profile: in-memory, zero setup, works offline

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Quiet the "dynamic agent loading" warning Mockito/ByteBuddy prints on JDK 21+.
    jvmArgs("-XX:+EnableDynamicAgentLoading", "-Xshare:off")
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
