package com.businessdatamanager.buildlogic.compliance

/**
 * Checks the release runtime classpath against SDKs the app must never ship (claude/main/privacy-legal.md,
 * *Banned SDKs*): data-transmitting SDKs (analytics, crash reporting, ads, attribution, push), network clients,
 * Google Play services and ML Kit, and bundled audio, video or image codecs (claude/features/capture.md).
 */
object DependencyCompliance {
    /** `group` prefixes (a group equal to or below the prefix) with the reason. */
    val BANNED_GROUPS = mapOf(
        "com.google.firebase" to "Firebase transmits data",
        "com.google.android.gms" to "Google Play services (data transmission, proprietary terms)",
        "com.google.mlkit" to "ML Kit (proprietary terms, may contact servers)",
        "com.google.android.ads" to "ads",
        "com.google.ads" to "ads",
        "com.crashlytics" to "crash reporting",
        "io.fabric" to "crash reporting",
        "io.sentry" to "crash reporting",
        "com.bugsnag" to "crash reporting",
        "com.instabug" to "crash reporting",
        "com.facebook.android" to "Facebook SDK transmits data",
        "com.appsflyer" to "attribution",
        "com.adjust.sdk" to "attribution",
        "com.amplitude" to "analytics",
        "com.mixpanel" to "analytics",
        "com.segment" to "analytics",
        "com.onesignal" to "push messaging",
        "com.unity3d.ads" to "ads",
        "com.applovin" to "ads",
        "com.squareup.okhttp3" to "network client",
        "com.squareup.okhttp" to "network client",
        "com.squareup.retrofit2" to "network client",
        "io.ktor" to "network client",
        "com.android.volley" to "network client",
        "org.chromium.net" to "network client",
        "com.arthenica" to "bundled codec (FFmpeg)",
        "org.bytedeco" to "bundled codec (FFmpeg)"
    )

    /** Module names of bundled codec libraries (whole words of the module name). */
    val BANNED_MODULES = mapOf(
        Regex(".*ffmpeg.*") to "bundled codec (FFmpeg)",
        Regex("(.*[-_.])?(lib)?opus([-_.].*)?") to "bundled codec (Opus)",
        Regex(".*fdk-aac.*") to "bundled codec (FDK-AAC)",
        Regex("(.*[-_.])?lame([-_.].*)?") to "bundled codec (LAME)",
        Regex("media3-decoder.*") to "Media3 decoder extension (bundled codec)"
    )

    /**
     * Banned modules the user approved individually, each allowed only while the module that needs it is on the
     * classpath too (claude/main/approvals.md, *Rule and gate exceptions*): the Play In-App Review library depends on
     * these two Google Play services modules.
     */
    val APPROVED_EXCEPTIONS = mapOf(
        "com.google.android.gms:play-services-basement" to "com.google.android.play:review",
        "com.google.android.gms:play-services-tasks" to "com.google.android.play:review"
    )

    /** @param modules `group:module` of every external module on the release runtime classpath */
    fun check(modules: Collection<String>): List<String> = modules.distinct().sorted().mapNotNull { coordinates ->
        if (APPROVED_EXCEPTIONS[coordinates]?.let { it in modules } == true) return@mapNotNull null
        val group = coordinates.substringBefore(':')
        val module = coordinates.substringAfter(':')
        val reason = BANNED_GROUPS.entries.firstOrNull { (prefix, _) -> group == prefix || group.startsWith("$prefix.") }
            ?.value
            ?: BANNED_MODULES.entries.firstOrNull { (pattern, _) -> pattern.matches(module) }?.value
        reason?.let { "Banned dependency $coordinates: $it (claude/main/privacy-legal.md, *Banned SDKs*)" }
    }
}
