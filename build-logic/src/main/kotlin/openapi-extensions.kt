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

import org.gradle.api.Project
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.kotlin.dsl.getByType
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

// definition what to generate, either the server or client stubs
enum class GenerateMode {
  Server,
  Client,
}

// registers a new openapi generate task and autoconfigures it
fun Project.registerOpenApiSpringGenerate(
  name: String,
  specName: String,
  specExtension: String = "yaml",
  basePackage: String,
  generator: GenerateMode,
  configure: GenerateTask.() -> Unit = {}
) = tasks.register(name, GenerateTask::class.java) {
  description = "OpenAPI generate Task for $specName"
  applyBaseOpenApiGenOptions(
    project = this@registerOpenApiSpringGenerate,
    specName = specName,
    specExtension = specExtension,
    basePackage = basePackage,
    generator = generator
  )
  configure()
}.also { generateTask ->
  plugins.withId("java") {
    extensions
      .getByType<SourceSetContainer>()
      .named("main") {
        java.srcDir(generateTask.map { "${it.outputDir.get()}/src/main/java" })
      }
  }
}

// utility to apply base options for the given task. can be overridden later by the caller
fun GenerateTask.applyBaseOpenApiGenOptions(
  project: Project,
  specName: String,
  specExtension: String = "yaml",
  basePackage: String,
  generator: GenerateMode
) {
  outputDir.convention(project.layout.buildDirectory.dir("generated-sources/$specName"))
  inputSpec.convention(project.layout.settingsDirectory.file(".openapi/$specName.$specExtension"))
  val ignoreFile = project.layout.settingsDirectory.file(".openapi-generator-ignore")
  if (ignoreFile.asFile.exists()) {
    ignoreFileOverride.convention(ignoreFile)
  }

  generateApiTests.convention(false)
  generateModelTests.convention(false)

  // generate spring-compatible files, either controllers or rest client interfaces
  generatorName.set("spring")
  when (generator) {
    GenerateMode.Server -> library.set("spring-boot")
    GenerateMode.Client -> library.set("spring-http-interface")
  }

  // configure the package names to follow a single style
  packageName.set(basePackage)
  apiPackage.set("$basePackage.api")
  modelPackage.set("$basePackage.model")
  invokerPackage.set("$basePackage.invoker")

  // default options, should be applicable to clients & servers
  additionalProperties.apply {
    put("useTags", "true")
    put("useRecords", "true")
    put("useJspecify", "true")
    put("useJackson3", "true")
    put("dateLibrary", "java8")
    put("useJakartaEe", "true")
    put("interfaceOnly", "true")
    put("useSwaggerUI", "false")
    put("useSpringBoot4", "true")
    put("openApiNullable", "false")
    put("generateBuilders", "true")
    put("annotationLibrary", "none")
    put("booleanGetterPrefix", "get")
    put("skipDefaultInterface", "true")
    put("documentationProvider", "none")
    put("containerDefaultToNull", "false")
    put("hideGenerationTimestamp", "true")
    put("useSpringBuiltInValidation", "true")
    put("configPackage", "$basePackage.config")
    put("generateJsonIncludeAnnotations", "true")
    put("generateJsonSetterNullsAnnotations", "true")
    put("optionalNonNullPropertyJsonInclude", "NON_NULL")
    put("optionalNonNullPropertyJsonSetterNulls", "SKIP")
    put("additionalEnumTypeAnnotations", "@SuppressWarnings(\"all\")")
    put("additionalModelTypeAnnotations", "@SuppressWarnings(\"all\")")
  }

  // specialized default mappings
  typeMappings.apply {
    put("BigDecimal", "java.math.BigDecimal")
    put("OffsetDateTime", "java.time.Instant")
    put("string+local-date-time", "LocalDateTime")
  }
  importMappings.apply {
    put("LocalDateTime", "java.time.LocalDateTime")
  }
}
