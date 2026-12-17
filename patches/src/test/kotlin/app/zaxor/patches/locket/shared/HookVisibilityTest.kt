// patches/src/test/kotlin/app/zaxor/patches/locket/shared/HookVisibilityTest.kt
// Kotlin / JUnit / Locket's own classes may only call public extension methods

package app.zaxor.patches.locket.shared

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Hooks put calls to the extension into Locket's classes, which live in other packages. A class or method there
 * that is not public throws IllegalAccessError on the phone (v25 crashed every activity start this way), and no
 * other test runs that code.
 */
class HookVisibilityTest {

    private val extensionPrefix = "Lapp/zaxor/extension/locket/"

    @Test
    fun everyHookTargetIsPublic() {
        val root = locateRepoRoot() ?: return
        val patchesRoot = File(root, "patches/src/main/kotlin/app/zaxor/patches/locket")
        val extRoot = File(root, "extensions/locket/src/main/java/app/zaxor/extension/locket")
        val sources = patchesRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .joinToString("\n") { it.readText() }

        val constants = Regex("""const val (\w+)\s*=\s*"($extensionPrefix\w+;)"""")
            .findAll(sources).associate { it.groupValues[1] to it.groupValues[2] }
        val targets = mutableSetOf<Pair<String, String>>()
        Regex("""(?:\$\{?(\w+)\}?|$extensionPrefix(\w+);)->(\w+)\(""").findAll(sources).forEach { match ->
            val className = match.groupValues[2].ifEmpty {
                constants[match.groupValues[1]]?.removePrefix(extensionPrefix)?.removeSuffix(";") ?: ""
            }
            if (className.isNotEmpty()) {
                targets.add(className to match.groupValues[3])
            }
        }
        assertTrue(targets.size > 50, "Expected many hook targets, found ${targets.size}")

        val problems = targets.mapNotNull { (className, method) ->
            val file = File(extRoot, "$className.java")
            if (!file.isFile) return@mapNotNull "$className: no source file"
            val text = file.readText()
            when {
                !Regex("""public\s+(?:final\s+)?(?:abstract\s+)?class\s+$className\b""").containsMatchIn(text) ->
                    "$className is not public (called as $method)"
                !Regex("""public\s+static\s+[\w<>\[\]., ]+\s+$method\s*\(""").containsMatchIn(text) ->
                    "$className.$method is not public static"
                else -> null
            }
        }
        assertTrue(problems.isEmpty(), "Hook targets Locket cannot reach:\n" + problems.joinToString("\n"))
    }

    private fun locateRepoRoot(): File? {
        var dir: File? = File(System.getProperty("user.dir")).canonicalFile
        repeat(4) {
            val current = dir ?: return null
            if (File(current, "extensions/locket/src/main/java").isDirectory) {
                return current
            }
            dir = current.parentFile
        }
        return null
    }
}
