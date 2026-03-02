import net.ltgt.gradle.errorprone.errorprone

plugins {
    java
    id("org.springframework.boot") version "4.0.3"
    id("io.spring.dependency-management") version "1.1.7"
    id("com.github.spotbugs") version "6.4.8"
    id("net.ltgt.errorprone") version "5.1.0"
    id("com.diffplug.spotless") version "8.2.1"
    id("me.champeau.jmh") version "0.7.2"
    jacoco
    pmd
}

group = "com.endpointsecurity"
version = "1.0.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // --- implementation ---
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("io.micrometer:micrometer-registry-prometheus")
    implementation("io.jsonwebtoken:jjwt-api:${property("jjwtVersion")}")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:${property("springdocVersion")}")
    implementation("com.bucket4j:bucket4j_jdk17-core:${property("bucket4jVersion")}")
    implementation("com.bucket4j:bucket4j_jdk17-lettuce:${property("bucket4jVersion")}")
    implementation("com.github.ben-manes.caffeine:caffeine:${property("caffeineVersion")}")

    // --- lombok ---
    compileOnly("org.projectlombok:lombok:${property("lombokVersion")}")
    annotationProcessor("org.projectlombok:lombok:${property("lombokVersion")}")

    // --- runtimeOnly ---
    runtimeOnly("io.jsonwebtoken:jjwt-impl:${property("jjwtVersion")}")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:${property("jjwtVersion")}")
    runtimeOnly("org.postgresql:postgresql")

    // --- errorprone ---
    errorprone("com.google.errorprone:error_prone_core:${property("errorproneVersion")}")

    // --- test ---
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("de.flapdoodle.embed:de.flapdoodle.embed.mongo.spring4x:${property("flapdoodleMongoVersion")}")
    testRuntimeOnly("com.h2database:h2")

    // --- spotbugs ---
    spotbugsPlugins("com.h3xstream.findsecbugs:findsecbugs-plugin:${property("findsecbugsVersion")}")
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// --- JMH Microbenchmarks ---
jmh {
    warmupIterations.set(2)
    iterations.set(5)
    fork.set(1)
    profilers.set(listOf("gc"))
    resultFormat.set("JSON")
}

// --- ErrorProne (compile-time analysis) ---
tasks.withType<JavaCompile>().configureEach {
    // Allow Lombok annotation processor to access internal JDK classes for Java 25 compatibility
    options.compilerArgs.addAll(listOf(
        "--add-opens=jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED",
        "--add-opens=jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED",
        "--add-opens=jdk.compiler/com.sun.tools.javac.main=ALL-UNNAMED",
        "--add-opens=jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED"
    ))
    
    options.errorprone {
        disableWarningsInGeneratedCode.set(true)
        disable("MissingSummary")         // Javadoc not required on every public method
        disable("InlineMeSuggester")      // Don't suggest @InlineMe on library code
    }
}

// --- Formatting: Spotless + palantir-java-format ---
spotless {
    java {
        target("src/*/java/**/*.java", "src/jmh/java/**/*.java")
        palantirJavaFormat("2.89.0")
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// --- Static Analysis: PMD ---
pmd {
    toolVersion = "7.22.0"
    isConsoleOutput = true
    ruleSets = listOf(file("config/pmd/ruleset.xml").absolutePath)
}

tasks.withType<Pmd> {
    ignoreFailures = false
    reports {
        html.required.set(true)
        xml.required.set(true)
    }
}

// Exclude JMH benchmarks from strict static analysis (non-production code)
tasks.matching { it.name == "pmdJmh" || it.name == "spotbugsJmh" }.configureEach {
    enabled = false
}

// --- Static Analysis: SpotBugs + Find Security Bugs ---
spotbugs {
    toolVersion.set("4.9.8")
    effort.set(com.github.spotbugs.snom.Effort.MAX)
    reportLevel.set(com.github.spotbugs.snom.Confidence.MEDIUM)
    ignoreFailures.set(false)
    excludeFilter.set(file("config/spotbugs/exclusions.xml"))
}

tasks.withType<com.github.spotbugs.snom.SpotBugsTask> {
    reports.create("html") {
        required.set(true)
    }
    reports.create("xml") {
        required.set(true)
    }
}

// --- Code Coverage: JaCoCo ---
jacoco {
    toolVersion = "0.8.14"
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.test {
    finalizedBy(tasks.jacocoTestReport)
}

