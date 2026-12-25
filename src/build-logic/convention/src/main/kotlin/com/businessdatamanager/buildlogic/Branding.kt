package com.businessdatamanager.buildlogic

import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.businessdatamanager.buildlogic.branding.BrandingLayers
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register

/**
 * Branding layers of `:app` (claude/main/branches.md, *Branding layers*), lowest priority first:
 * 1. `branding/res`: main app branding (master-owned; may be empty),
 * 2. `domain/master/branding/res`: master domain branding,
 * 3. `domain/<active>/branding/res`: the active domain's branding (skipped in master, where it is layer 2).
 * Android rejects the same resource in two folders of one source set, so the layers are merged into one generated
 * resource folder per variant instead of being added side by side. Debug builds get "(debug)" after the app name.
 */
internal fun Project.configureBrandingLayers(domainModule: String) {
    val layers = listOf(
        "branding/res",
        "$MASTER_DOMAIN_DIR/branding/res",
        "${domainModule.removePrefix(":").replace(':', '/')}/branding/res",
    ).distinct()
    extensions.configure<ApplicationAndroidComponentsExtension> {
        onVariants { variant ->
            val name = "merge${variant.name.replaceFirstChar { it.uppercase() }}BrandingResources"
            val merge = tasks.register<MergeBrandingResourcesTask>(name) {
                layerPaths.set(layers)
                layerDirs.from(layers.map { rootDir.resolve(it) })
                appNameSuffix.set(if (variant.buildType == "debug") " (debug)" else "")
            }
            variant.sources.res?.addGeneratedSourceDirectory(merge, MergeBrandingResourcesTask::outputDir)
        }
    }
}

private const val MASTER_DOMAIN_DIR = "domain/master"

/** Merges the branding layers; a later layer overrides an earlier one per resource (`BrandingLayers`). */
@CacheableTask
abstract class MergeBrandingResourcesTask : DefaultTask() {
    /** The layer folders relative to the root, in priority order (lowest first); part of the cache key. */
    @get:Input
    abstract val layerPaths: ListProperty<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val layerDirs: ConfigurableFileCollection

    @get:Input
    abstract val appNameSuffix: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun merge() {
        // ConfigurableFileCollection keeps the order in which the folders were added.
        BrandingLayers.merge(layerDirs.files.toList(), outputDir.get().asFile, appNameSuffix.get())
    }
}
