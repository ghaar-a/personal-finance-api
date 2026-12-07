plugins {
	java
	jacoco
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "br.com.tr.finances"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

// OBRIGATÓRIO PARA DOCKER v29: Força o motor a falar API moderna
configurations.all {
	resolutionStrategy {
		force("com.github.docker-java:docker-java-core:3.4.0")
		force("com.github.docker-java:docker-java-transport-httpclient5:3.4.0")
	}
}

dependencies {
	// ===== CORE =====
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")

	// ===== FLYWAY =====
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-database-postgresql")

	// ===== WEB + SECURITY =====
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")

	// ===== PASSWORD HASHING (Argon2id) =====
	// Required by Spring Security's Argon2PasswordEncoder.
	implementation("org.bouncycastle:bcprov-jdk18on:1.87")

	// ===== JSON (Jackson 3) =====
	implementation("org.springframework.boot:spring-boot-starter-jackson")

	// ===== MAPPING =====
	implementation("org.mapstruct:mapstruct:1.6.3")
	annotationProcessor("org.mapstruct:mapstruct-processor:1.6.3")

	// Integração entre Lombok e MapStruct
	annotationProcessor("org.projectlombok:lombok-mapstruct-binding:0.2.0")

	// ===== RATE LIMIT =====
	implementation("com.bucket4j:bucket4j-core:8.10.1")

	// ===== JWT =====
	implementation("io.jsonwebtoken:jjwt-api:0.12.5")
	runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.5")
	runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.5")

	// ===== DATABASE =====
	runtimeOnly("org.postgresql:postgresql")

	// ===== LOMBOK =====
	compileOnly("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok")

	// ===== SECURITY (XSS Sanitizer) =====
	implementation("com.googlecode.owasp-java-html-sanitizer:owasp-java-html-sanitizer:20261110.1")

	// ===== TESTES =====
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.testcontainers:testcontainers-postgresql:2.0.5")
	testImplementation("org.testcontainers:testcontainers:2.0.5")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter:2.0.5")

	testCompileOnly("org.projectlombok:lombok")
	testAnnotationProcessor("org.projectlombok:lombok")
	testAnnotationProcessor("org.mapstruct:mapstruct-processor:1.6.3")
	testAnnotationProcessor("org.projectlombok:lombok-mapstruct-binding:0.2.0")

	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

jacoco {
	toolVersion = "0.8.13"
}

tasks.withType<Test> {
	useJUnitPlatform()

	testLogging {
		events("passed", "skipped", "failed")
		showStackTraces = true
		exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
	}

	finalizedBy(tasks.named("jacocoTestReport"))
}

tasks.named<org.gradle.testing.jacoco.tasks.JacocoReport>("jacocoTestReport") {
	reports {
		xml.required.set(true)
		html.required.set(true)
		csv.required.set(false)
	}
}

// Coverage gate: the build fails if coverage drops below these floors.
// Current coverage is ~99.8% instructions / ~97.9% branches; the floors leave
// headroom (e.g. for the untested main() method) while still catching regressions.
tasks.named<org.gradle.testing.jacoco.tasks.JacocoCoverageVerification>("jacocoTestCoverageVerification") {
	violationRules {
		rule {
			limit {
				counter = "INSTRUCTION"
				value = "COVEREDRATIO"
				minimum = "0.95".toBigDecimal()
			}
			limit {
				counter = "BRANCH"
				value = "COVEREDRATIO"
				minimum = "0.90".toBigDecimal()
			}
		}
	}
}

tasks.named("check") {
	dependsOn(tasks.named("jacocoTestCoverageVerification"))
}