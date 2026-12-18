/*
 * This file is part of simrail-tools-backend, licensed under the MIT License (MIT).
 *
 * Copyright (c) 2024-present Pasqual Koschmieder and contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

plugins {
  id("sit.api-docs-conventions")
  id("sit.spring-boot-conventions")
  id("sit.openapi-conventions")
  id("sit.mapstruct-conventions")
}

openApiValidate {
  inputSpec.set(layout.settingsDirectory.file(".openapi/sit-api.yaml").asFile.path)
}

tasks.named("check") {
  dependsOn(tasks.named("openApiValidate"))
}

val generateSitApi = registerOpenApiSpringGenerate(
  name = "generateSitApi",
  specName = "sit-api",
  basePackage = "tools.simrail.backend.api.generated.openapi",
  generator = GenerateMode.Server,
) {
  schemaMappings.put("ProblemDetail", "org.springframework.http.ProblemDetail")
  schemaMappings.put("GeoJsonFeatureCollection", "tools.simrail.backend.api.journey.route.GeoJsonFeatureCollection")
}

tasks.named("compileJava") {
  dependsOn(generateSitApi)
}

dependencies {
  implementation(projects.common)
  implementation(projects.database)
  implementation(projects.externalApiClient)

  implementation("org.postgresql:postgresql")
  implementation("com.github.ben-manes.caffeine:caffeine")
  implementation("io.micrometer:micrometer-registry-prometheus")

  implementation("org.springframework.boot:spring-boot-starter-jooq")
  implementation("org.springframework.boot:spring-boot-starter-cache")
  implementation("org.springframework.boot:spring-boot-starter-webmvc")
  implementation("org.springframework.boot:spring-boot-starter-actuator")
  implementation("org.springframework.boot:spring-boot-starter-restclient")
  implementation("org.springframework.boot:spring-boot-starter-validation")

  developmentOnly("org.springframework.boot:spring-boot-devtools")

  testImplementation(libs.wiremockSpringBoot)
  testImplementation("org.flywaydb:flyway-database-postgresql")
  testImplementation("org.testcontainers:testcontainers-postgresql")
  testImplementation("org.springframework.boot:spring-boot-starter-flyway")
  testImplementation("org.springframework.boot:spring-boot-testcontainers")
  testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
