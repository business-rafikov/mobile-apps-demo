package com.businessdatamanager.buildlogic

import com.businessdatamanager.buildlogic.config.DomainProperties
import com.businessdatamanager.buildlogic.release.ReleaseTests
import com.businessdatamanager.buildlogic.release.ScanDecisions
import com.businessdatamanager.buildlogic.release.ScanResults
import com.businessdatamanager.buildlogic.release.ScanTool
import com.businessdatamanager.buildlogic.release.ScannedRelease
import com.businessdatamanager.buildlogic.release.scanRecord
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.register
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault

/**
 * The release scans of every release build (claude/main/scanning.md): `checkReleaseScanTools` before the long tests,
 * `runReleaseScans` after them and before the release artifact is packaged.
 */
internal fun Project.configureReleaseScans(domain: DomainBuildProperties, releaseArtifactTasks: Set<String>) {
    val tools = tasks.register<CheckScanToolsTask>("checkReleaseScanTools") {
        group = "verification"
        description = "Checks that the tools of the release scans are installed."
        directory.set(rootProject.layout.projectDirectory)
        searchPath.set(providers.environmentVariable("PATH"))
    }
    val scans = tasks.register<ReleaseScansTask>("runReleaseScans") {
        group = "verification"
        description = "Runs the release scans and fails while a finding is undecided."
        dependsOn(tools)
        directory.set(rootProject.layout.projectDirectory)
        searchPath.set(providers.environmentVariable("PATH"))
        output.set(layout.buildDirectory.dir("release/scans"))
        shippedModules.set(
            provider { configurations.getByName("releaseRuntimeClasspath") }
                .flatMap { it.incoming.resolutionResult.rootComponent }
                .map(::externalModules)
        )
        versionName.set(domain.versionName)
        versionCode.set(domain.versionCode)
        domainId.set(domain.values.getValue(DomainProperties.KEY_DOMAIN_ID))
    }
    rootProject.allprojects.forEach { module ->
        val tests = module.tasks.named { it in ReleaseTests.TASKS }
        tests.configureEach { shouldRunAfter(tools) }
        scans.configure { mustRunAfter(tests) }
    }
    tasks.named { it in releaseArtifactTasks }.configureEach { dependsOn(scans) }
}

/** Runs programs in the Gradle root. */
abstract class ScanProcessTask : DefaultTask() {
    @get:Internal
    abstract val directory: DirectoryProperty

    @get:Internal
    abstract val searchPath: Property<String>

    @get:Inject
    abstract val processes: ExecOperations

    /** The standard output of [command]; `null` when the program is not installed. */
    protected fun outputOf(vararg command: String, success: Set<Int> = setOf(0)): String? {
        val program = program(command.first()) ?: return null
        val out = ByteArrayOutputStream()
        val result = processes.exec {
            workingDir(directory)
            commandLine(listOf(program.path) + command.drop(1))
            standardOutput = out
            isIgnoreExitValue = true
        }
        if (result.exitValue !in success) {
            throw GradleException("Release build blocked: `${command.first()}` failed with code ${result.exitValue}.")
        }
        return out.toString(Charsets.UTF_8)
    }

    /** Looked up in the PATH of this build: the Gradle daemon may be older than the installation of a tool. */
    private fun program(name: String): File? = searchPath.get().split(File.pathSeparator)
        .flatMap { folder -> EXTENSIONS.map { File(folder, name + it) } }
        .firstOrNull { it.isFile && it.canExecute() }

    protected fun git(vararg arguments: String): String =
        outputOf("git", *arguments) ?: throw GradleException("Release build blocked: git is missing.")

    private companion object {
        /** None, and those of Windows. */
        val EXTENSIONS = listOf("", ".exe", ".bat", ".cmd")
    }
}

@DisableCachingByDefault(because = "Checks the installed programs")
abstract class CheckScanToolsTask : ScanProcessTask() {
    @TaskAction
    fun check() {
        val problems = ScanTool.entries.mapNotNull { it.problem(outputOf(it.command, "--version")) }
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString(
                    "\n  - ",
                    prefix = "Release build blocked: the release scans need their tools (claude/main/scanning.md, " +
                        "*Tools*):\n  - "
                )
            )
        }
    }
}

@DisableCachingByDefault(because = "New vulnerabilities become known at any time")
abstract class ReleaseScansTask : ScanProcessTask() {
    @get:Internal
    abstract val output: DirectoryProperty

    @get:Internal
    abstract val shippedModules: ListProperty<String>

    @get:Internal
    abstract val versionName: Property<String>

    @get:Internal
    abstract val versionCode: Property<Int>

    @get:Internal
    abstract val domainId: Property<String>

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun scan() {
        val target = output.get().asFile.apply { mkdirs() }
        val commands = mutableListOf<Pair<String, String>>()
        val vulnerabilities = run(commands, ScanTool.OSV_SCANNER, OSV_COMMAND, success = setOf(0, OSV_FOUND))
        target.resolve("osv.json").writeText(vulnerabilities)
        val licences = target.resolve("scancode.json").apply { delete() }
        run(commands, ScanTool.SCANCODE, SCANCODE_COMMAND + licences.path + repositoryFiles().path)

        val findings = ScanResults.vulnerabilities(vulnerabilities, shippedModules.get().toSet()) +
            ScanResults.licences(licences.readText()) + ScanResults.SNIPPETS_NOT_RUN
        val release = release()
        val decided = target.resolve("decisions.txt")
        val decisions = ScanDecisions.parse(if (decided.exists()) decided.readText() else "", release.id)
        target.resolve("scan-record.md").writeText(scanRecord(release, commands, findings, decisions))

        val template = target.resolve("undecided.txt").apply { delete() }
        val undecided = findings.filter { decisions.of(it) == null }
        if (undecided.isEmpty()) return
        template.writeText(ScanDecisions.template(release.id, undecided))
        throw GradleException(
            "Release build blocked: ${undecided.size} of ${findings.size} scan findings need the user's decision " +
                "(claude/main/scanning.md, *Findings*). They are listed in $template; the decisions belong in $decided."
        )
    }

    private fun run(
        commands: MutableList<Pair<String, String>>,
        tool: ScanTool,
        arguments: List<String>,
        success: Set<Int> = setOf(0)
    ): String {
        val version = outputOf(tool.command, "--version")?.lineSequence()?.first().orEmpty()
        val command = listOf(tool.command) + arguments
        commands += "${tool.title} ($version)" to command.joinToString(" ")
        return outputOf(*command.toTypedArray(), success = success)
            ?: throw GradleException("Release build blocked: ${tool.title} is missing.")
    }

    /** A copy of what git would commit, without third-party files whose origin is documented. */
    private fun repositoryFiles(): File {
        val root = directory.get().asFile
        val names = git("ls-files", "-z", "--cached", "--others", "--exclude-standard").split('\u0000')
            .filter { it.isNotEmpty() && it !in DOCUMENTED && root.resolve(it).isFile }
        val copy = temporaryDir.resolve("files")
        files.delete { delete(copy) }
        names.forEach { root.resolve(it).copyTo(copy.resolve(it)) }
        return copy
    }

    private fun release() = ScannedRelease(
        time = Instant.now().truncatedTo(ChronoUnit.MINUTES).toString(),
        versionName = versionName.get(),
        versionCode = versionCode.get(),
        domain = domainId.get(),
        branch = git("rev-parse", "--abbrev-ref", "HEAD").trim(),
        commit = git("rev-parse", "HEAD").trim(),
        hasUncommittedChanges = git("status", "--porcelain").isNotBlank()
    )

    private companion object {
        val OSV_COMMAND =
            listOf("scan", "source", "--format", "json", "--lockfile", "gradle/verification-metadata.xml")

        /** OSV-Scanner's exit code for "vulnerabilities found". */
        const val OSV_FOUND = 1

        val SCANCODE_COMMAND = listOf("--license", "--copyright", "--info", "--strip-root", "--json-pp")

        /** The Gradle wrapper (claude/main/scanning.md, *Provenance scan*). */
        val DOCUMENTED = setOf("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar")
    }
}
