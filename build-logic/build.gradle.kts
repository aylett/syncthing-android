plugins {
  `kotlin-dsl`
}

kotlin {
  jvmToolchain(21)
}

dependencies {
  implementation(enforcedPlatform(libs.asm.bom))
  implementation(libs.endive.build.time.compiler)
  implementation(libs.endive.wasm)
  implementation(libs.javaparser.core)
}

gradlePlugin {
  plugins {
    create("wasmConsumer") {
      id = "uk.aylett.syncthing.wasm-consumer"
      implementationClass = "uk.aylett.syncthing.build.TranslatedConsumerPlugin"
    }
    create("wasm") {
      id = "uk.aylett.syncthing.wasm"
      implementationClass = "uk.aylett.syncthing.build.WasmPlugin"
    }
  }
}
