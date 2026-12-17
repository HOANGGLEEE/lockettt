// patches/src/test/kotlin/app/zaxor/patches/locket/widget/WidgetStylePatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for WidgetStylePatch

package app.zaxor.patches.locket.widget

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WidgetStylePatchTest {
    @Test
    fun `the layout has every view the extension asks for`() {
        val layout = assertNotNull(widgetResource("zaxor_widget.xml")).use { it.readBytes().decodeToString() }
        val source = File("../extensions/locket/src/main/java/app/zaxor/extension/locket/LocketWidgetStyle.java").readText()
        val asked = Regex("""id\(res, pkg, "([a-z]+)"\)""").findAll(source).map { it.groupValues[1] }.toSet()
        val there = Regex("""@\+id/zaxor_widget_([a-z]+)""").findAll(layout).map { it.groupValues[1] }.toSet()
        assertEquals(there, asked)
        // Locket's widget has a view with this id as well; launchers must not find that one alone.
        assertTrue("android:id=\"@android:id/background\"" in layout)
    }

    @Test
    fun `no bundled file begins with a comment, which breaks the compiled XML`() {
        for (name in WIDGET_RESOURCES.keys) {
            val text = assertNotNull(widgetResource(name), name).use { it.readBytes().decodeToString() }
            assertTrue(text.lines()[1].startsWith("<") && !text.contains("<!--"), name)
        }
    }
}
