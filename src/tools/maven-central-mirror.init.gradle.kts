// Cloud containers only: resolves Maven Central artifacts from Google's mirror of it. Installed by tools/cloud-setup.sh.
// Why and under which conditions: claude/dev/local-environment.md, *Maven Central mirror*.
val mirror = uri("https://maven-central.storage-download.googleapis.com/maven2/")

fun RepositoryHandler.useMirror() = withType(MavenArtifactRepository::class.java).configureEach {
    if (url.host == "repo.maven.apache.org") setUrl(mirror)
}

beforeSettings {
    // The Plugin Portal redirects library requests to Maven Central, so the mirror comes first.
    pluginManagement.repositories.maven {
        name = "MavenCentralMirror"
        setUrl(mirror)
    }
    pluginManagement.repositories.gradlePluginPortal()
    pluginManagement.repositories.useMirror()
    dependencyResolutionManagement.repositories.useMirror()
}

allprojects {
    buildscript.repositories.useMirror()
    repositories.useMirror()
    // Robolectric downloads its Android runtime itself, outside Gradle's repositories.
    tasks.withType(Test::class.java).configureEach {
        systemProperty("robolectric.dependency.repo.id", "MavenCentralMirror")
        systemProperty("robolectric.dependency.repo.url", mirror.toString().removeSuffix("/"))
    }
}
