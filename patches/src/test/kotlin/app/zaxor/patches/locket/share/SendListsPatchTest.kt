// patches/src/test/kotlin/app/zaxor/patches/locket/share/SendListsPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for SendListsPatch

package app.zaxor.patches.locket.share

import app.zaxor.patches.locket.shared.hermes.HermesMutation
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SendListsPatchTest {

    private fun extensionSource(name: String): String {
        val path = "extensions/locket/src/main/java/app/zaxor/extension/locket/$name.java"
        val file = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, path) }.firstOrNull { it.isFile }
        return assertNotNull(file, "Missing $path").readText()
    }

    private fun constant(source: String, name: String): String =
        assertNotNull(Regex("""String $name = "([^"]+)";""").find(source), "Missing $name").groupValues[1]

    @Test
    fun `JavaScript and the extension use the same names`() {
        val source = extensionSource("LocketSendLists")
        val mutation = HermesMutation.SendLists()
        assertEquals(constant(source, "CELL_ID"), mutation.cell)
        assertEquals(constant(source, "CHANNEL"), mutation.channel)
        assertTrue("\"locket:\" + LocketSendLists.CHANNEL + \":\"" in extensionSource("LocketBridgeDispatcher"))
    }

    @Test
    fun `the cell value is published under the id of the cell`() {
        assertTrue("values.put(LocketSendLists.CELL_ID, cell)" in extensionSource("LocketPatchesRuntime"))
    }
}
