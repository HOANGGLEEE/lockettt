// patches/src/test/kotlin/app/zaxor/patches/locket/camera/BurstPhotoboothPatchTest.kt
// Kotlin / kotlin.test + JUnit (JVM 11) / Unit tests for BurstPhotoboothPatch

package app.zaxor.patches.locket.camera

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BurstPhotoboothPatchTest {
    @Test
    fun `every painted frame is bundled as a WebP picture with transparency`() {
        for (name in BOOTH_PICTURES) {
            val bytes = assertNotNull(boothFile("$name.webp"), name).use { it.readBytes() }
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII), name)
            assertEquals("WEBPVP8X", String(bytes, 8, 8, Charsets.US_ASCII), name)
            assertTrue(bytes[20].toInt() and 0x10 != 0, "$name has no see-through cells")
        }
    }

    @Test
    fun `every handwriting is bundled and used by the extension`() {
        val art = File("../extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothArt.java").readText()
        assertEquals(BOOTH_HANDS, Regex("""= handwriting\("([a-z]+)",""").findAll(art).map { it.groupValues[1] }.toList())
        for (name in BOOTH_HANDS) {
            val head = assertNotNull(boothFile("$name.ttf"), name).use { it.readNBytes(4) }
            assertEquals(listOf<Byte>(0, 1, 0, 0), head.toList(), name)
        }
    }

    @Test
    fun `the extension shows the same pictures from the same folder`() {
        val source = File("../extensions/locket/src/main/java/app/zaxor/extension/locket/LocketBoothPictures.java").readText()
        val ids = Regex("""frame\("([a-z_]+)",""").findAll(source).map { it.groupValues[1] }.toList()
        assertEquals(BOOTH_PICTURES, ids)
        assertTrue("\"${BOOTH_PICTURE_FOLDER.removePrefix("assets/")}/\"" in source)
    }
}
