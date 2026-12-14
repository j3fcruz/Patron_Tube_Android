package com.patronhubdevs.tube.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Zero-ad policy guard: fails if an advertising/analytics/attribution SDK, ad-ID permission or ad-related
 * identifier appears in the Gradle files, manifest, resources or sources. It scans text only, so it
 * complements (does not replace) `./gradlew :app:dependencies` on a machine with the Android toolchain.
 *
 * Scope note: this covers what PatronTube controls. Advertising shown by YouTube inside its own embedded
 * player is YouTube's and is neither blocked nor hidden by this app.
 */
class NoAdsPolicyTest {
    private val forbidden = listOf(
        "play-services-ads", "com.google.android.gms.ads", "googlemobileads", "admob", "googlesyndication", "doubleclick",
        "applovin", "unity3d.ads", "unityads", "audiencenetwork", "com.facebook.ads", "ironsource", "levelplay",
        "advertisingidclient", "play-services-appset", "installreferrer",
        "firebase", "crashlytics", "play-services-measurement", "google-analytics", "appsflyer", "com.adjust.sdk",
        "mixpanel", "amplitude", "io.sentry", "com.segment", "branch.io", "kochava", "singular.net",
    )

    private fun projectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        error("project root (settings.gradle.kts) not found from ${System.getProperty("user.dir")}")
    }

    private fun scannedFiles(): List<File> {
        val root = projectRoot()
        val fixed = listOf("settings.gradle.kts", "build.gradle.kts", "gradle/libs.versions.toml", "app/build.gradle.kts", "app/proguard-rules.pro", "app/src/main/AndroidManifest.xml")
            .map { File(root, it) }.filter { it.isFile }
        val main = File(root, "app/src/main")
        val tree = main.walkTopDown().filter { f ->
            f.isFile && f.extension in setOf("kt", "xml", "json", "properties", "txt") && !f.path.contains("/build/")
        }.toList()
        return (fixed + tree).distinct()
    }

    @Test fun `no advertising or tracking SDK is referenced anywhere in the project`() {
        val hits = mutableListOf<String>()
        for (file in scannedFiles()) {
            file.readLines().forEachIndexed { i, line ->
                val l = line.lowercase()
                forbidden.firstOrNull { l.contains(it) }?.let { hits += "${file.name}:${i + 1} contains \"$it\"" }
            }
        }
        assertEquals("advertising/tracking references found: $hits", emptyList<String>(), hits)
    }

    @Test fun `manifest requests only the audited permissions and removes advertising ones`() {
        val manifest = File(projectRoot(), "app/src/main/AndroidManifest.xml").readText()
        val permissions = Regex("<uses-permission\\s+([^>]*?)/>", RegexOption.DOT_MATCHES_ALL).findAll(manifest).map { it.groupValues[1] }.toList()
        val granted = permissions.filterNot { it.contains("tools:node=\"remove\"") }
            .map { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }.toSet()
        assertEquals(
            setOf(
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            ),
            granted,
        )
        for (name in listOf(
            "com.google.android.gms.permission.AD_ID",
            "android.permission.ACCESS_ADSERVICES_AD_ID",
            "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
            "android.permission.ACCESS_ADSERVICES_TOPICS",
        )) {
            assertTrue("$name must be removed from the merged manifest", permissions.any { it.contains(name) && it.contains("tools:node=\"remove\"") })
        }
    }
}
