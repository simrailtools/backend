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
  `java-library`
  id("sit.quality-conventions")
  id("sit.jooq-conventions")
}

dependencies {
  api(projects.common)
  api(libs.jooq)

  implementation("org.springframework:spring-tx")
  implementation("org.springframework:spring-context")
  implementation("tools.jackson.core:jackson-databind")

  testImplementation("org.springframework.boot:spring-boot-starter-jooq")
  testImplementation("org.springframework.boot:spring-boot-testcontainers")
  testImplementation("org.testcontainers:testcontainers-postgresql")
  testImplementation("org.postgresql:postgresql")
  testImplementation("org.springframework.boot:spring-boot-starter-flyway")
  testImplementation("org.flywaydb:flyway-database-postgresql")
}

// the flyway migrations are shipped with this module, only the collector executes them
tasks.withType<ProcessResources>().configureEach {
  from(layout.projectDirectory.dir("flyway")) {
    into("db/migration")
    include("*.sql")
  }
}

jooq {
  configuration {
    generator {
      target {
        packageName = "tools.simrail.backend.database.generated.jooq"
      }

      database {
        forcedTypes {
          forcedType {
            userType = "tools.simrail.backend.common.server.SimRailServerRegion"
            isEnumConverter = true
            includeExpression = "server\\.region"
          }
          forcedType {
            userType = "tools.simrail.backend.common.server.SimRailServerScenery"
            isEnumConverter = true
            includeExpression = "server\\.scenery"
          }
          forcedType {
            userType = "tools.simrail.backend.common.journey.JourneyTransportType"
            isEnumConverter = true
            includeExpression = "journey_transport\\.type"
          }
          forcedType {
            userType = "tools.simrail.backend.common.journey.JourneyEventType"
            isEnumConverter = true
            includeExpression = "journey_event(_actual)?\\.event_type"
          }
          forcedType {
            userType = "tools.simrail.backend.common.journey.JourneyStopType"
            isEnumConverter = true
            includeExpression = "journey_event\\.stop_type"
          }
          forcedType {
            userType = "tools.simrail.backend.common.vehicle.JourneyVehicleStatus"
            isEnumConverter = true
            includeExpression = "journey_vehicle_sequence\\.status"
          }
          forcedType {
            name = "JSONB"
            userType = "java.util.List<java.lang.String>"
            converter = "tools.simrail.backend.database.converter.StringListJsonbConverter"
            includeExpression = "server\\.tags|dispatch_post\\.image_urls"
          }
          forcedType {
            name = "JSONB"
            userType = "java.util.List<tools.simrail.backend.common.vehicle.JourneyVehicle>"
            converter = "tools.simrail.backend.database.converter.JourneyVehicleListJsonbConverter"
            includeExpression = "journey_vehicle_sequence\\.vehicles"
          }
        }
      }
    }
  }
}
