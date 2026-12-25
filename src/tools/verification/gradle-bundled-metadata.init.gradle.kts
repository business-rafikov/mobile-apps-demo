// Records the metadata (.module, .pom) of the Groovy, Kotlin and kotlinx libraries bundled with the Gradle
// distribution, which Android Studio's sync resolves but no command-line task does.
// Used only by tools/update-dependency-verification.sh (claude/main/architecture.md, *Dependency verification*).
import java.util.Properties

val bundledGroups = setOf("org.apache.groovy", "org.jetbrains.kotlin", "org.jetbrains.kotlinx")

rootProject {
    tasks.register("resolveGradleBundledMetadata") {
        doLast {
            // Each bundled module has a `<name>.properties` file with its exact coordinates in the distribution's lib.
            val coordinates = gradle.gradleHomeDir!!.resolve("lib")
                .listFiles { file -> file.extension == "properties" }.orEmpty()
                .mapNotNull { file ->
                    val properties = Properties().apply { file.reader().use { load(it) } }
                    val group = properties.getProperty("alias.group")
                    if (group in bundledGroups) {
                        "$group:${properties.getProperty("alias.name")}:${properties.getProperty("alias.version")}"
                    } else {
                        null
                    }
                }
                .sorted()
            val configuration = project.configurations.detachedConfiguration(
                *coordinates.map { project.dependencies.create(it) }.toTypedArray()
            ).apply { isTransitive = false }
            // Resolving the graph downloads only the metadata, never the jars.
            val resolved = configuration.incoming.resolutionResult.allComponents.size - 1
            logger.lifecycle("Resolved the metadata of $resolved Gradle-bundled modules")
        }
    }
}
