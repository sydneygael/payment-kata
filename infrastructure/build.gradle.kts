plugins {
    id("org.springframework.boot")
}

java {
    withSourcesJar()
}

dependencies {
    implementation(platform("org.springframework.ai:spring-ai-bom:2.1.1"))
    implementation("org.springframework.ai:spring-ai-starter-model-ollama")
    implementation("org.springframework.ai:spring-ai-vector-store")

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.springframework.boot:spring-boot-starter-batch")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("com.h2database:h2")
    runtimeOnly("org.postgresql:postgresql")
    testImplementation("org.testcontainers:testcontainers")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    implementation(project(":domain"))

    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.test {
    useJUnitPlatform {
        excludeTags("ai-eval", "pgvector")
    }
}

tasks.register<Test>("pgvectorTest") {
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("pgvector") }
}

tasks.register<Test>("aiCompare") {
    group = "verification"
    description = "Compare local and cloud Ollama with synthetic fixtures (opt-in, may consume quota)."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("ai-eval") }
    systemProperty("ai.compare", "true")
    outputs.upToDateWhen { false }
}

tasks.register<Test>("aiEval") {
    group = "verification"
    description = "Evaluates the investigation assistant against a local Ollama model (opt-in)."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("ai-eval")
    }
    outputs.upToDateWhen { false }
}

tasks.withType<org.springframework.boot.gradle.tasks.bundling.BootJar> {
    mainClass.set("org.kata.payment.infrastructure.PaymentApplication")
    archiveFileName.set("payment.jar")
}
