plugins {
  alias(libs.plugins.aboutlibraries) apply false
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.kotlin.jvm) apply false
  alias(libs.plugins.sonarqube)
  alias(libs.plugins.spotless)
  id("eu.aylett.conventions.ide-support") version "0.7.1"
}

sonar {
  properties {
    // Not part of this build, so Sonar would otherwise not see it.
    property("sonar.sources", "build-logic/src/main/kotlin")
    // What we translate is generated, and there is a great deal of it.
    property("sonar.exclusions", "**/build/**")
    // Nothing can measure these: the build logic has no tests, and the C runs as translated WASM.
    property("sonar.coverage.exclusions", "build-logic/**,sqlite/native/**")
  }
}

spotless {
  kotlin {
    target("**/src/**/*.kt")
    ktlint()
      // Compose names composable functions in PascalCase, which the standard naming rule would
      // otherwise flag on every screen and dialog. Set here rather than in .editorconfig because
      // Spotless does not pick the project's .editorconfig up for this step.
      .editorConfigOverride(
        mapOf("ktlint_function_naming_ignore_when_annotated_with" to "Composable"),
      )
    licenseHeaderFile(rootProject.file("config/license-header.txt"))
  }
  kotlinGradle {
    target("**/*.gradle.kts")
    ktlint()
  }
}
