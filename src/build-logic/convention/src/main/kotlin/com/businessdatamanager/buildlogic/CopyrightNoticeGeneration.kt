package com.businessdatamanager.buildlogic

import com.businessdatamanager.buildlogic.legal.CopyrightNotice
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.kotlin.dsl.register
import java.time.Year

/**
 * Writes the filled copyright notice to `app/build/legal/COPYRIGHT` before every app build
 * (claude/main/architecture.md, *Copyright notice*). Publisher details stay out of committed files
 * (claude/dev/local-environment.md).
 */
internal fun Project.configureCopyrightNotice(values: Map<String, String>) {
    val generate = tasks.register<GenerateCopyrightNoticeTask>("generateCopyrightNotice") {
        template.set(rootProject.layout.projectDirectory.file(CopyrightNotice.TEMPLATE_FILE))
        this.values.set(values.filterKeys { it in CopyrightNotice.KEYS })
        output.set(layout.buildDirectory.file("legal/${CopyrightNotice.TEMPLATE_FILE}"))
    }
    tasks.named { it == "preBuild" }.configureEach { dependsOn(generate) }
}

/** Untracked: the notice carries the current year, so it is regenerated on every build. */
@UntrackedTask(because = "The notice contains the current year")
abstract class GenerateCopyrightNoticeTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val template: RegularFileProperty

    @get:Input
    abstract val values: MapProperty<String, String>

    @get:OutputFile
    abstract val output: RegularFileProperty

    @TaskAction
    fun generate() {
        val text = CopyrightNotice.fill(template.get().asFile.readText(), values.get(), Year.now().value)
        output.get().asFile.writeText(text)
    }
}
