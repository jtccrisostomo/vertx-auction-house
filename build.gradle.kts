import com.github.spotbugs.snom.Confidence
import com.github.spotbugs.snom.Effort
import com.github.spotbugs.snom.SpotBugsTask

plugins {
    java
    application
    checkstyle
    jacoco
    alias(libs.plugins.spotbugs)
}

group = "io.github.jccrisostomo"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.vertx.core)
    implementation(libs.vertx.web)
    implementation(libs.vertx.pg.client)
    implementation(libs.password4j)
    implementation(libs.vertx.auth.jwt)

    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.flyway.core)

    testRuntimeOnly(libs.flyway.postgresql)
    testRuntimeOnly(libs.postgresql.jdbc)
    testRuntimeOnly(libs.junit.platform.launcher)

    compileOnly(libs.spotbugs.annotations)
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

application {
    mainClass = "io.github.jccrisostomo.auctionhouse.AuctionHouseApplication"
}

checkstyle {
    toolVersion = libs.versions.checkstyle.get()
    configFile = file("config/checkstyle/checkstyle.xml")
    isIgnoreFailures = false
    maxErrors = 0
    maxWarnings = 0
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

spotbugs {
    ignoreFailures = false
    effort = Effort.MAX
    reportLevel = Confidence.MEDIUM
}

tasks.withType<SpotBugsTask>().configureEach {
    reports.create("html") {
        required = true
        outputLocation = layout.buildDirectory
            .file("reports/spotbugs/${this@configureEach.name}.html")
        setStylesheet("fancy-hist.xsl")
    }
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)

    reports {
        html.required = true
        xml.required = true
        csv.required = false
    }
}

val startDevDatabase = tasks.register<Exec>("startDevDatabase") {
    group = "development"
    description = "Start the local PostgreSQL container."
    commandLine("docker", "compose", "up", "-d", "postgres")
}

val migrateDevDatabase = tasks.register<Exec>("migrateDevDatabase") {
    group = "development"
    description = "Apply Flyway database migrations."
    dependsOn(startDevDatabase)
    commandLine("docker", "compose", "run", "--rm", "flyway", "migrate")
}

tasks.register("devSetup") {
    group = "development"
    description = "Prepare the local development database."
    dependsOn(migrateDevDatabase)
}

tasks.named<JavaExec>("run") {
    val envFile = layout.projectDirectory.file(".env").asFile

    if (envFile.exists()) {
        envFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .filter { "=" in it }
            .forEach { line ->
                val name = line.substringBefore("=").trim()
                val value = line.substringAfter("=").trim()
                    .removeSurrounding("\"")
                    .removeSurrounding("'")

                environment(name, value)
            }
    }
}
