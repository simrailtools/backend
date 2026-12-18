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

import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.api.tasks.testing.logging.TestStackTraceFilter
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
  java
}

group = "tools.simrail.backend"
version = providers.gradleProperty("app.version").getOrElse("0.0.0-dev")

dependencies {
  implementation(platform(SpringBootPlugin.BOM_COORDINATES))
  annotationProcessor(platform(SpringBootPlugin.BOM_COORDINATES))
  testImplementation(platform(SpringBootPlugin.BOM_COORDINATES))

  testRuntimeOnly("org.junit.platform:junit-platform-launcher")
  testImplementation("org.springframework.boot:spring-boot-starter-test")
}

java {
  sourceCompatibility = JavaVersion.VERSION_27
  targetCompatibility = JavaVersion.VERSION_27
  toolchain {
    vendor = JvmVendorSpec.AZUL
    languageVersion = JavaLanguageVersion.of(27)
  }
}

tasks.withType<JavaCompile>().configureEach {
  options.encoding = "UTF-8"
  options.isIncremental = true
  options.compilerArgs.addAll(
    listOf(
      "-proc:full",
      "-parameters",
      "--enable-preview",
      "-Xlint:all",         // enable all warnings
      "-Xlint:-serial",     // reduce warning size for the following warning types
      "-Xlint:-module",
      "-Xlint:-preview",
      "-Xlint:-unchecked",
      "-Xlint:-classfile",
      "-Xlint:-processing",
      "-Xlint:-deprecation",
      "-Xlint:-requires-automatic",
      "-Xlint:-missing-explicit-ctor",
      "-Xlint:-requires-transitive-automatic",
    )
  )
}

tasks.withType<Javadoc>().configureEach {
  (options as StandardJavadocDocletOptions).apply {
    addBooleanOption("-enable-preview", true)
    addStringOption("-release", "27")
  }
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
  jvmArgs(
    "--enable-preview",
    "--enable-native-access=ALL-UNNAMED",
    "--sun-misc-unsafe-memory-access=deny",
    // enable dynamic agent loading for mockito
    "-XX:+EnableDynamicAgentLoading",
  )
  outputs.upToDateWhen { false } // forces re-running of tests
  testLogging {
    exceptionFormat = TestExceptionFormat.FULL
    events(*TestLogEvent.entries.toTypedArray())
    stackTraceFilters(TestStackTraceFilter.TRUNCATE)
  }
}

tasks.named<Test>("test") {
  useJUnitPlatform {
    excludeTags("live")
  }
}

tasks.register<Test>("liveTest") {
  description = "Runs the tests that call the real upstream apis."
  group = LifecycleBasePlugin.VERIFICATION_GROUP
  classpath = sourceSets.test.get().runtimeClasspath
  testClassesDirs = sourceSets.test.get().output.classesDirs
  useJUnitPlatform {
    includeTags("live")
  }
  failOnNoDiscoveredTests = false
}

// add all compileOnly dependencies to the test classpath as well
configurations {
  testCompileClasspath {
    extendsFrom(compileOnly.get())
  }
  testRuntimeClasspath {
    extendsFrom(compileOnly.get())
  }
}

// just drop checker-qual from the classpath, it's not needed anyway
configurations.configureEach {
  exclude(group = "org.checkerframework", module = "checker-qual")
}
