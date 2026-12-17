// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketSettingsGroupTest.java
// Java / JUnit4 (JVM) / Unit tests for the groups of the settings screen

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class LocketSettingsGroupTest {

    private final Map<LocketSettingsGroup, List<LocketPatchFeature>> arranged = LocketSettingsGroup.arrange();

    @Test
    public void everySettingIsInExactlyOneGroup() {
        Set<LocketPatchFeature> seen = new HashSet<>();
        for (List<LocketPatchFeature> features : arranged.values()) {
            for (LocketPatchFeature feature : features) {
                assertTrue(feature + " appears twice", seen.add(feature));
            }
        }
        assertEquals(LocketPatchFeature.values().length, seen.size());
    }

    @Test
    public void noSettingLandedInTheFallbackGroup() {
        List<LocketPatchFeature> system = arranged.get(LocketSettingsGroup.SYSTEM);
        assertEquals("Sort new features into a fitting group",
                LocketPatchFeature.REMOTE_CONFIG_EXPLORER, system.get(system.size() - 1));
    }

    @Test
    public void groupsStaySmallEnoughToOverlook() {
        for (Map.Entry<LocketSettingsGroup, List<LocketPatchFeature>> entry : arranged.entrySet()) {
            int size = entry.getValue().size();
            assertTrue(entry.getKey() + " has " + size, size >= 3 && size <= 12);
        }
    }

    @Test
    public void onlySettingsWithoutSwitchOrOptionAreCalledBuiltIn() {
        for (Map.Entry<LocketSettingsGroup, List<LocketPatchFeature>> entry : arranged.entrySet()) {
            for (LocketPatchFeature feature : entry.getValue()) {
                boolean fixed = !feature.isToggleable() && LocketPatchOption.forFeature(feature).isEmpty();
                assertEquals(feature.toString(), entry.getKey() == LocketSettingsGroup.BUILT_IN, fixed);
            }
        }
    }

    @Test
    public void namesAreThereInBothLanguages() {
        Set<String> titles = new HashSet<>();
        for (LocketSettingsGroup group : LocketSettingsGroup.values()) {
            assertTrue(group.titleVi, titles.add(group.titleVi));
            assertFalse(group.titleEn.isEmpty() || group.subtitleVi.isEmpty() || group.subtitleEn.isEmpty());
            assertTrue(group.icon.startsWith("ic_"));
        }
    }
}
