plugins {
    id("org.springframework.boot")
}

java {
    withSourcesJar()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.springframework.boot:spring-boot-starter-batch")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("com.h2database:h2")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    implementation(project(":domain"))

    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.withType<org.springframework.boot.gradle.tasks.bundling.BootJar> {
    mainClass.set("org.kata.payment.infrastructure.PaymentApplication")
    archiveFileName.set("payment.jar")
}
