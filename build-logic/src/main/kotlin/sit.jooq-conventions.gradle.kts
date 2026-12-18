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
  id("sit.java-conventions")
  id("org.jooq.jooq-codegen-gradle")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val jooqMigrationsDir = layout.buildDirectory.dir("jooq-migrations")
val jooqGeneratedSourcesDir = layout.buildDirectory.dir("generated-sources/jooq")

// H2 cannot index CLOBs, which DDLDatabase uses for PostgreSQL TEXT.
// Only adapt column declarations in the build copy, preserving the original migrations.
val prepareJooqMigrations = tasks.register<Sync>("prepareJooqMigrations") {
  description = "Prepares Flyway scripts for jOOQ's H2 schema simulation."
  filteringCharset = "UTF-8"
  into(jooqMigrationsDir)
  from(layout.projectDirectory.dir("flyway")) { include("*.sql") }

  val textColumn = Regex("""^(\s+(?:"(?:[^"]|"")*"|[A-Za-z_][A-Za-z0-9_]*)\s+)TEXT\b""", RegexOption.IGNORE_CASE)
  filter { line: String -> textColumn.replaceFirst(line, $$"$1VARCHAR") }
}

dependencies {
  implementation(libs.findLibrary("jooq").get())
  jooqCodegen(libs.findLibrary("jooqMetaExtensions").get())
}

jooq {
  configuration {
    generator {
      target {
        directory = jooqGeneratedSourcesDir.get().asFile.path
      }

      generate {
        daos = false
        pojos = false
        records = true
        fluentSetters = true
        javaTimeTypes = true
        jpaAnnotations = false
        generatedAnnotation = false

        nonnullAnnotation = true
        nullableAnnotation = true
        nonnullAnnotationType = "org.jspecify.annotations.NonNull"
        nullableAnnotationType = "org.jspecify.annotations.Nullable"
      }

      database {
        name = "org.jooq.meta.extensions.ddl.DDLDatabase"
        forcedTypes {
          forcedType {
            name = "INTEGER"
            includeTypes = "SMALLINT"
          }
          forcedType {
            name = "INSTANT"
            includeTypes = "(?i:TIMESTAMP\\ WITH\\ TIME\\ ZONE)"
          }
        }
        properties {
          property {
            key = "scripts"
            value = jooqMigrationsDir.get().file("*.sql").asFile.path
          }
          property {
            key = "sort"
            value = "flyway"
          }
          property {
            key = "defaultNameCase"
            value = "lower"
          }
          property {
            key = "unqualifiedSchema"
            value = "none"
          }
        }
      }
    }
  }
}

tasks.named("jooqCodegen") {
  inputs.files(prepareJooqMigrations).withPathSensitivity(PathSensitivity.RELATIVE)
}

tasks.named<JavaCompile>("compileJava") {
  dependsOn(tasks.named("jooqCodegen"))
}
