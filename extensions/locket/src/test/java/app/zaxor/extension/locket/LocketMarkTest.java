// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketMarkTest.java
// Java / JUnit 4 / The mod stays on with the author's name and turns off without it

package app.zaxor.extension.locket;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import app.zaxor.aurora.AuroraAboutDialog;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

public class LocketMarkTest {

    private static boolean found(String text, String wanted) throws Exception {
        return LocketMark.contains(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),
                wanted.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void theRealNamesPass() {
        assertTrue(LocketMark.matches(AuroraAboutDialog.BRAND, AuroraAboutDialog.MAINTAINER_URL,
                AuroraAboutDialog.PROJECT_REPOSITORY));
        assertTrue(LocketMark.intact());
    }

    @Test
    public void anyOtherNameFails() {
        String url = AuroraAboutDialog.MAINTAINER_URL;
        String repo = AuroraAboutDialog.PROJECT_REPOSITORY;
        assertFalse(LocketMark.matches("HoangLe2", url, repo));
        assertFalse(LocketMark.matches("Hoangle", url, repo));
        assertFalse(LocketMark.matches("", url, repo));
        assertFalse(LocketMark.matches(AuroraAboutDialog.BRAND, "https://github.com/someone", repo));
        assertFalse(LocketMark.matches(AuroraAboutDialog.BRAND, url, "someone/lockettt"));
    }

    @Test
    public void theRowIsTheOneThePatchWrites() throws Exception {
        assertArrayEquals("HoangLe Locket".getBytes(StandardCharsets.UTF_8), LocketMark.row());
        File patch = new File("../../patches/src/main/kotlin/app/zaxor/patches/locket/settings/LocketSettingsMenuPatch.kt");
        String source = new String(Files.readAllBytes(patch.toPath()), StandardCharsets.UTF_8);
        assertTrue(source.contains("rowTitle = \"" + new String(LocketMark.row(), StandardCharsets.UTF_8) + "\""));
    }

    @Test
    public void theRowIsFoundAnywhereInTheJavaScript() throws Exception {
        String row = new String(LocketMark.row(), StandardCharsets.UTF_8);
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 70_000; i++) {
            big.append("HoangLe Lock");
        }
        assertTrue(found(big + row + "tail", row));
        assertTrue(found("HoangLe HoangLe Locket", row));
        assertFalse(found(big.toString(), row));
        assertFalse(found("Someone Locket", row));
        assertFalse(found("", row));
    }
}
