import com.google.protobuf.gradle.*

plugins {
    alias(libs.plugins.protobuf)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `java-test-fixtures`
}

kotlin {
    jvmToolchain(17)
}

val traceSchemas by configurations.creating { isTransitive = false }
val extractTraceSchemas by tasks.registering(Sync::class) {
    from({ zipTree(traceSchemas.singleFile) }) {
        include(
            "opentelemetry/proto/common/v1/common.proto",
            "opentelemetry/proto/resource/v1/resource.proto",
            "opentelemetry/proto/trace/v1/trace.proto",
            "opentelemetry/proto/collector/trace/v1/trace_service.proto",
        )
    }
    into(layout.buildDirectory.dir("trace-schemas"))
}
sourceSets.main { proto.srcDir(extractTraceSchemas) }

protobuf {
    protoc { artifact = "com.google.protobuf:protoc:${libs.versions.protobuf.get()}" }
    generateProtoTasks {
        all().configureEach {
            builtins {
                named("java") { option("lite") }
            }
        }
    }
}

dependencies {
    implementation(libs.protobuf.lite)
    traceSchemas(libs.otel.proto)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.core)
    implementation(libs.commons.compress)
    implementation(libs.snakeyaml.engine)
    implementation(libs.jsoup)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.conscrypt.openjdk.uber)
    testImplementation(libs.sqlite.jdbc)

    testFixturesImplementation(libs.junit)
    testFixturesImplementation(libs.sqlite.jdbc)
    testFixturesImplementation(libs.serialization.json)
}

val knowledgeIndex by tasks.registering(JavaExec::class) {
    val resources = file("src/main/resources")
    val out = layout.buildDirectory.dir("generated/knowledge-index")
    inputs.dir(resources.resolve("knowledge")).withPropertyName("knowledge")
    inputs.dir(resources.resolve("skills")).withPropertyName("skills")
    outputs.dir(out)
    classpath = sourceSets.main.get().output.classesDirs + configurations.runtimeClasspath.get()
    mainClass.set("com.nosih.core.learn.knowledge.KnowledgeIndex")
    argumentProviders.add(
        CommandLineArgumentProvider {
            listOf(resources.absolutePath, out.get().file("knowledge/index.json").asFile.absolutePath)
        },
    )
}
sourceSets.main { resources.srcDir(knowledgeIndex) }

// Exclude cross-language and upstream monorepo tests that depend on external companion directories
// not present in NOSIH so :nosih-core runs cleanly standalone on the JVM.
val externalRepoTests = listOf(
    "**/RemoteCliContractTest*",
    "**/RelayGatewayIntegrationTest*",
    "**/core/DocsConsistencyTest*",
    "**/core/RepoRulesTest*",
    "**/docs/ReadmeSectionsTest*",
    "**/docs/ReadmeTranslationsTest*",
    "**/capability/PackageDependencyTest*",
    "**/action/SingleEntryTest*",
    "**/prompt/RegexPortabilityTest*",
    "**/general/MemoryRequestsTest*",
    "**/eval/TaskSetTest*",
    "**/eval/RescoreEvalRun*",
)

tasks.test {
    exclude(externalRepoTests)
    classpath = sourceSets.main.get().output + classpath
    systemProperty("nosih.snapshotDir", file("src/test/resources/loop-snapshots").absolutePath)
    systemProperty("nosih.promptSurfaceDir", file("src/test/resources/prompt-surface").absolutePath)
    val updateSnapshots = project.hasProperty("updateSnapshots")
    inputs.property("updateSnapshots", updateSnapshots)
    if (updateSnapshots) {
        systemProperty("nosih.updateSnapshots", "true")
        outputs.upToDateWhen { false }
    }
}
