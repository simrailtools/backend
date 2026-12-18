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

import com.diffplug.spotless.LineEnding
import java.nio.charset.StandardCharsets

plugins {
  id("sit.java-conventions")
  checkstyle
  id("com.diffplug.spotless")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

checkstyle {
  maxErrors = 0
  maxWarnings = 0
  configFile = layout.settingsDirectory.file("checkstyle.xml").asFile
  toolVersion = libs.findVersion("checkstyleTools").get().requiredVersion
}

spotless {
  java {
    endWithNewline()
    removeUnusedImports()
    lineEndings = LineEnding.UNIX
    encoding = StandardCharsets.UTF_8
    licenseHeaderFile(project.isolated.rootProject.projectDirectory.file("license_header.txt"))
    target("src/**/*.java") // only check actual handwritten source files, exclude generated sources
  }
}

tasks.checkstyleMain {
  source = fileTree("src/main/java")
}

tasks.checkstyleTest {
  enabled = false
}
