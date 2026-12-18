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

import org.apache.tools.ant.filters.ReplaceTokens
import org.springframework.boot.gradle.plugin.SpringBootPlugin
import org.springframework.boot.gradle.tasks.bundling.BootJar
import org.springframework.boot.gradle.tasks.run.BootRun

plugins {
  id("sit.quality-conventions")
  id("org.springframework.boot")
}

dependencies {
  developmentOnly(platform(SpringBootPlugin.BOM_COORDINATES))
}

val projectVersion = version.toString()
tasks.withType<ProcessResources>().configureEach {
  val tokens = mapOf("project.version" to projectVersion)
  inputs.properties(tokens)
  filesMatching(listOf("*.properties", "*.yml", "*.yaml")) {
    filter(ReplaceTokens::class, mapOf("tokens" to tokens))
  }
}

tasks.withType<BootRun>().configureEach {
  jvmArgs("--enable-preview", "--enable-native-access=ALL-UNNAMED")
}

tasks.register<Copy>("buildForDocker") {
  description = "Copies the boot jar without the version suffix to build/libs/docker."
  from(tasks.named<BootJar>("bootJar"))
  into(layout.buildDirectory.dir("libs/docker"))
  val versionSuffix = "-$projectVersion"
  rename { fileName -> fileName.replace(versionSuffix, "") }
}
