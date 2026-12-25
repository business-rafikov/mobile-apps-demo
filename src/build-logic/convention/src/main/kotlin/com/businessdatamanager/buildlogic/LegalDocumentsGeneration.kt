package com.businessdatamanager.buildlogic

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.businessdatamanager.buildlogic.legal.LegalDocuments
import com.businessdatamanager.buildlogic.legal.LegalTextCheck
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.of
import org.gradle.kotlin.dsl.register
import java.io.File
import java.time.Year

/**
 * Bundles the legal texts of English and every supported language as assets `legal/<lang>/<document>.md`, with their
 * HTML comments removed (claude/main/legal-texts.md, *Rendering in the app*), after [LegalTextCheck]. A language without
 * its own texts falls back to English at display time.
 */
internal fun Project.configureLegalAssets(languages: List<String>, values: Map<String, String>) {
    val source = rootProject.layout.projectDirectory.dir(LegalDocuments.SOURCE_DIR)
    extensions.configure<ApplicationAndroidComponentsExtension> {
        onVariants { variant ->
            val name = "generate${variant.name.replaceFirstChar { it.uppercase() }}LegalAssets"
            val copy = tasks.register<GenerateLegalAssetsTask>(name) {
                sourceDir.set(source)
                this.languages.set((listOf(FALLBACK_LANGUAGE) + languages).distinct())
                this.values.set(values.filterKeys { it in LegalTextCheck.PLACEHOLDER_KEYS.values })
            }
            variant.sources.assets?.addGeneratedSourceDirectory(copy, GenerateLegalAssetsTask::outputDir)
        }
    }
}

/**
 * Generates `LegalDocs` into the given source folder: `VERSION` (`LEGAL_DOCS_VERSION`, claude/main/legal-texts.md,
 * *Versioning & acceptance*) from the `Version` headers of all legal texts, and the year of the build for the copyright
 * line (claude/main/architecture.md, *Copyright notice*).
 */
internal fun Project.registerLegalDocsVersion(packageName: String, outputDir: File) =
    tasks.register<GenerateLegalDocsVersionTask>("generateLegalDocsVersion") {
        sourceDir.set(rootProject.layout.projectDirectory.dir(LegalDocuments.SOURCE_DIR))
        this.packageName.set(packageName)
        copyrightYear.set(providers.of(BuildYear::class) {})
        this.outputDir.set(outputDir)
    }

/** Read anew by every build, also from the configuration cache. */
abstract class BuildYear : ValueSource<Int, ValueSourceParameters.None> {
    override fun obtain(): Int = Year.now().value
}

private const val FALLBACK_LANGUAGE = "en"

private fun File.documents(): Map<String, List<File>> =
    listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }
        .flatMap { lang -> LegalDocuments.DOCUMENTS.keys.map { lang.resolve("$it.md") }.filter { it.isFile } }
        .groupBy { it.nameWithoutExtension }

@CacheableTask
abstract class GenerateLegalAssetsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    @get:Input
    abstract val languages: ListProperty<String>

    @get:Input
    abstract val values: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val out = outputDir.get().asFile.apply { deleteRecursively() }
        val source = sourceDir.get().asFile
        val missing = LegalTextCheck.missing(source.resolve(LegalTextCheck.MISSING_FILE).readText())
        val texts = languages.get().associateWith { lang ->
            LegalDocuments.DOCUMENTS.keys.map { source.resolve("$lang/$it.md") }.filter { it.isFile }
                .associate { it.nameWithoutExtension to it.readText() }
        }
        val problems = LegalTextCheck.check(texts, languages.get(), missing, values.get())
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString("\n  - ", prefix = "Legal texts (claude/main/legal-texts.md, *Build check*):\n  - ")
            )
        }
        // A marked language keeps its unfinished texts out of the app.
        texts.filterKeys { it !in missing }.forEach { (lang, documents) ->
            documents.forEach { (name, text) ->
                out.resolve("${LegalDocuments.ASSET_DIR}/$lang/$name.md")
                    .apply { parentFile.mkdirs() }
                    .writeText(LegalDocuments.strip(text))
            }
        }
    }
}

@CacheableTask
abstract class GenerateLegalDocsVersionTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    @get:Input
    abstract val packageName: Property<String>

    @get:Input
    abstract val copyrightYear: Property<Int>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val version = LegalDocuments.docsVersion(
            sourceDir.get().asFile.documents().mapValues { (_, files) -> files.map { it.readText() } }
        )
        val pkg = packageName.get()
        val source = """
            |// Generated by build-logic from the legal texts in claude/legal/. Do not edit.
            |package $pkg
            |
            |/** The legal documents of this build (claude/main/legal-texts.md). */
            |object LegalDocs {
            |    /** `LEGAL_DOCS_VERSION`: the version of each document, stored with every acceptance. */
            |    const val VERSION: String = "$version"
            |
            |    /** The year of this build, for the copyright line. */
            |    const val COPYRIGHT_YEAR: Int = ${copyrightYear.get()}
            |}
            |
        """.trimMargin()
        val dir = outputDir.get().asFile.apply { deleteRecursively() }
        dir.resolve(pkg.replace('.', '/')).apply { mkdirs() }.resolve("LegalDocs.kt").writeText(source)
    }
}
