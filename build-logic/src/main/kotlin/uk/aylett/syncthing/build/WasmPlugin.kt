/*
 * Copyright 2026 Andrew Aylett
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package uk.aylett.syncthing.build

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.testing.Test
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

/**
 * Translates a WASM module and adds the result to a JVM library's main source set.
 *
 * The function bodies are bytecode already, so are packaged as a jar, which the module publishes
 * beside its own.
 *
 * Also measures what the module's tests cover, leaving out what was translated.
 */
class WasmPlugin : Plugin<Project> {
  override fun apply(project: Project): Unit =
    with(project) {
      pluginManager.apply("java-library")
      pluginManager.apply(TranslatedConsumerPlugin::class.java)
      val extension = extensions.create("wasm", WasmExtension::class.java)

      val translate =
        tasks.register("translateWasm", TranslateWasmTask::class.java) {
          wasmFile.set(extension.wasmFile)
          moduleName.set(extension.moduleName)
          moduleInterface.set(extension.moduleInterface)
          interpreted.set(extension.interpreted)
          classesDirectory.set(layout.buildDirectory.dir("wasm/classes"))
          sourcesDirectory.set(layout.buildDirectory.dir("wasm/sources"))
          resourcesDirectory.set(layout.buildDirectory.dir("wasm/resources"))
        }

      val jar =
        tasks.register("translatedJar", Jar::class.java) {
          from(translate.flatMap { it.classesDirectory })
          from(translate.flatMap { it.resourcesDirectory })
          archiveBaseName.set("translated")
          destinationDirectory.set(layout.buildDirectory.dir("wasm/jar"))
        }

      extensions
        .getByType(JavaPluginExtension::class.java)
        .sourceSets
        .getByName("main")
        .java
        .srcDir(translate.flatMap { it.sourcesDirectory })
      // Not a dependency on the jar as a file, which Android would instrument for coverage.
      dependencies.add("compileOnly", files(jar))
      dependencies.add("testImplementation", files(jar))
      publish(jar)

      measureCoverage()
    }

  /**
   * Adds the translated jar to what a module that depends on this one runs with.
   *
   * To measure coverage, Android rewrites every class of the modules in the build. That pushes the
   * translated methods over the JVM's limit, so we also offer the jars as though that had been done.
   * The only coverage that we take from a device is the app's own.
   */
  private fun Project.publish(translatedJar: TaskProvider<Jar>) {
    val runtimeElements = configurations.getByName("runtimeElements")
    runtimeElements.outgoing.artifact(translatedJar)
    // The names that Android gives to what it has instrumented.
    listOf("jacoco-instrumented-classes", "jacoco-classes-jar").forEach { instrumented ->
      runtimeElements.outgoing.variants.create(instrumented) {
        listOf(tasks.named("jar", Jar::class.java), translatedJar).forEach { jar ->
          artifact(jar) { type = instrumented }
        }
      }
    }
  }

  private fun Project.measureCoverage() {
    pluginManager.apply("jacoco")

    tasks.withType(Test::class.java).configureEach {
      extensions.getByType(JacocoTaskExtension::class.java).apply {
        // Only our own code. Instrumenting the translated modules would slow the tests badly, and
        // fail on their larger methods.
        includes = listOf("uk.aylett.syncthing.*")
        excludes = listOf("uk.aylett.syncthing.*.wasm.*")
      }
      finalizedBy("jacocoTestReport")
    }

    tasks.named("jacocoTestReport", JacocoReport::class.java) {
      dependsOn("test")
      // Sonar reads only the XML.
      reports.xml.required.set(true)
      // The loaders for the translated modules are generated too.
      val classes = classDirectories.files
      classDirectories.setFrom(classes.map { fileTree(it) { exclude("**/wasm/**") } })
    }
  }
}

abstract class WasmExtension {
  abstract val wasmFile: RegularFileProperty
  abstract val moduleName: Property<String>
  abstract val moduleInterface: Property<String>
  abstract val interpreted: SetProperty<String>
}
