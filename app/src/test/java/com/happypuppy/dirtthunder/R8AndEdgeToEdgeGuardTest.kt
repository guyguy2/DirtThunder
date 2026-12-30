package com.happypuppy.dirtthunder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Canonical static guard test for HappyPuppyApps libGDX games.
 *
 * Enforces:
 * - Minimal JNI-only R8 rules (no blanket com.badlogic.gdx wildcards or -dontwarn)
 * - API 35+ edge-to-edge values-v35/styles.xml without deprecated bar colors
 * - Offline-first manifest (no INTERNET permission)
 * - targetSdk >= 36 in app/build.gradle.kts
 * - No debug-signing fallback on release builds
 */
class R8AndEdgeToEdgeGuardTest {

    private fun appFile(relativePath: String): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val direct = File(cwd, relativePath)
        if (direct.exists()) return direct
        val underApp = File(cwd, "app/$relativePath")
        if (underApp.exists()) return underApp
        return direct
    }

    @Test
    fun proguardRulesUseMinimalJniOnlyKeeps() {
        val rulesFile = appFile("proguard-rules.pro")
        assertTrue("Missing ${rulesFile.path}", rulesFile.exists())
        val activeLines = rulesFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        val joined = activeLines.joinToString("\n")

        assertTrue(
            "proguard-rules.pro must keep native methods",
            joined.contains("native <methods>;"),
        )
        assertFalse(
            "Remove blanket -dontwarn com.badlogic.gdx.** rule",
            activeLines.any { it.startsWith("-dontwarn com.badlogic.gdx.") },
        )
        assertFalse(
            "Remove blanket -keep class com.badlogic.gdx.backends.android.** wildcard",
            activeLines.any { it.contains("com.badlogic.gdx.backends.android.**") },
        )
        assertFalse(
            "Remove blanket -keep class com.badlogic.gdx.graphics.** wildcard",
            activeLines.any { it.contains("com.badlogic.gdx.graphics.**") },
        )
        assertFalse(
            "Remove blanket -keep class com.badlogic.gdx.utils.** wildcard",
            activeLines.any { it.contains("com.badlogic.gdx.utils.**") },
        )
    }

    @Test
    fun valuesV35StylesSupportEdgeToEdgeWithoutDeprecatedBarColors() {
        val stylesFile = appFile("src/main/res/values-v35/styles.xml")
        assertTrue("Missing ${stylesFile.path}", stylesFile.exists())
        val text = stylesFile.readText()

        assertTrue(
            "values-v35/styles.xml must set windowLayoutInDisplayCutoutMode=always",
            text.contains("""name="android:windowLayoutInDisplayCutoutMode">always"""),
        )
        assertFalse(
            "values-v35/styles.xml must not set deprecated statusBarColor",
            text.contains("android:statusBarColor"),
        )
        assertFalse(
            "values-v35/styles.xml must not set deprecated navigationBarColor",
            text.contains("android:navigationBarColor"),
        )
    }

    @Test
    fun manifestDoesNotRequestInternetPermission() {
        val manifestFile = appFile("src/main/AndroidManifest.xml")
        assertTrue("Missing ${manifestFile.path}", manifestFile.exists())
        val text = manifestFile.readText()

        assertFalse(
            "Offline-first game must not declare android.permission.INTERNET",
            text.contains("android.permission.INTERNET"),
        )
    }

    @Test
    fun gradleTargetsApi36WithoutReleaseDebugSigningFallback() {
        val gradleFile = appFile("build.gradle.kts")
        assertTrue("Missing ${gradleFile.path}", gradleFile.exists())
        val text = gradleFile.readText()

        val targetMatch = Regex("""targetSdk\s*=\s*(\d+)""").find(text)
        assertTrue("targetSdk not found in ${gradleFile.path}", targetMatch != null)
        val targetSdk = targetMatch!!.groupValues[1].toInt()
        assertTrue("targetSdk $targetSdk must be >= 36", targetSdk >= 36)

        val releaseBlock = Regex("""release\s*\{([\s\S]*?)^\s{4}\}""", RegexOption.MULTILINE)
            .find(text)?.groupValues?.get(1) ?: ""
        assertFalse(
            "release buildType must not fall back to debug signingConfig",
            releaseBlock.contains("""signingConfigs.getByName("debug")"""),
        )
    }

    @Test
    fun simPackageHasZeroAndroidOrLibGdxImports() {
        val simDir = appFile("src/main/java/com/happypuppy/dirtthunder/sim")
        assertTrue("Missing sim dir ${simDir.path}", simDir.isDirectory)
        val files = simDir.listFiles { f -> f.extension == "kt" } ?: emptyArray()
        assertTrue("sim/ should contain Kotlin files", files.isNotEmpty())
        for (file in files) {
            val text = file.readText()
            assertFalse(
                "sim/${file.name} must not import android.*",
                text.contains("import android."),
            )
            assertFalse(
                "sim/${file.name} must not import com.badlogic.gdx.*",
                text.contains("import com.badlogic.gdx."),
            )
        }
    }
}
