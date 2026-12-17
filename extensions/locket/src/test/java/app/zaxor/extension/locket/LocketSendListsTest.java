// extensions/locket/src/test/java/app/zaxor/extension/locket/LocketSendListsTest.java
// Java / JUnit 4 / Unit tests for the saved recipient lists

package app.zaxor.extension.locket;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

public class LocketSendListsTest {

    private static final List<LocketSendLists.Friend> FRIENDS = Arrays.asList(
            new LocketSendLists.Friend("u1", "Thu Hà", "https://x/1.jpg"),
            new LocketSendLists.Friend("u2", "Đức", ""),
            new LocketSendLists.Friend("u3", "Minh Anh", ""));

    /** What the added cell sends: the selection, then Locket's items with "everyone", a group and the cell itself. */
    private static String tap(String chosen) {
        return "[" + chosen + ",["
                + "{\"kind\":\"friend\",\"user\":{\"uid\":\"SelectableFriendCell\",\"first_name\":\"Danh sách\"}},"
                + "{\"kind\":\"all\",\"uid\":\"__ALL_FRIENDS__\",\"first_name\":\"Tất cả\"},"
                + "{\"kind\":\"group\",\"group\":{\"id\":\"g1\",\"users\":[\"u1\",\"u2\"]}},"
                + "{\"kind\":\"friend\",\"user\":{\"uid\":\"u1\",\"first_name\":\"Thu\",\"last_name\":\"Hà\",\"profile_picture_url\":\"https://x/1.jpg\"}},"
                + "{\"kind\":\"friend\",\"user\":{\"uid\":\"u2\",\"first_name\":\"Đức\",\"last_name\":null,\"profile_picture_url\":null}}]]";
    }

    @Test
    public void theRowGivesOnlyRealFriends() {
        LocketSendLists.Row row = LocketSendLists.readRow(tap("[\"u2\",\"left\"]"));
        assertEquals(2, row.friends.size());
        assertEquals("Thu Hà", row.friends.get(0).name);
        assertEquals("https://x/1.jpg", row.friends.get(0).picture);
        assertEquals("Đức", row.friends.get(1).name);
        assertEquals("", row.friends.get(1).picture);
        assertEquals(Collections.singleton("u2"), row.chosen);
    }

    @Test
    public void everyoneIsNoSelectionOfFriends() {
        assertTrue(LocketSendLists.readRow(tap("[\"" + LocketSendLists.EVERYONE + "\"]")).chosen.isEmpty());
    }

    @Test
    public void aBrokenTapLeavesAnEmptyRow() {
        for (String broken : new String[]{"", "x", "{}", "[]", "[null,null]", "[[],[1,null,{}]]"}) {
            LocketSendLists.Row row = LocketSendLists.readRow(broken);
            assertTrue(broken, row.friends.isEmpty() && row.chosen.isEmpty());
        }
    }

    @Test
    public void listsSurviveSaving() {
        List<LocketSendLists.SendList> lists = LocketSendLists.read(LocketSendLists.write(Arrays.asList(
                new LocketSendLists.SendList("Nhà \"mình\"", Arrays.asList("u1", "u2", "u1")),
                new LocketSendLists.SendList("Lớp", Collections.singletonList("u3")))));
        assertEquals(2, lists.size());
        assertEquals("Nhà \"mình\"", lists.get(0).name);
        assertEquals(Arrays.asList("u1", "u2"), lists.get(0).members);
        assertEquals("Lớp", lists.get(1).name);
        assertTrue(LocketSendLists.read("").isEmpty());
        assertTrue(LocketSendLists.read("no json").isEmpty());
        assertTrue(LocketSendLists.read("[{\"name\":\"x\"},5,{\"name\":\"y\",\"members\":[]}]").isEmpty());
    }

    @Test
    public void whoLeftTheFriendsIsNotSelected() {
        assertEquals(Arrays.asList("u1", "u3"),
                LocketSendLists.reachable(Arrays.asList("u3", "gone", "u1"), FRIENDS));
        assertFalse(LocketSendLists.choose(Collections.emptyList()));
    }

    @Test
    public void aListWithoutNameIsNamedAfterItsFriends() {
        LinkedHashSet<String> all = new LinkedHashSet<>(Arrays.asList("u1", "u2", "u3"));
        assertEquals("Thu, Đức +1", LocketSendLists.nameFor("  ", all, FRIENDS));
        assertEquals("Thu", LocketSendLists.nameFor(null, Collections.singleton("u1"), FRIENDS));
        assertEquals("Hội bạn thân", LocketSendLists.nameFor("  Hội  bạn thân ", all, FRIENDS));
        StringBuilder hearts = new StringBuilder();
        for (int i = 0; i < 60; i++) {
            hearts.append("\uD83D\uDC9B");
        }
        String cut = LocketSendLists.nameFor(hearts.toString(), all, FRIENDS);
        assertEquals(40, cut.codePointCount(0, cut.length()));
        assertTrue(Character.isLowSurrogate(cut.charAt(cut.length() - 1)));
    }

    @Test
    public void theSearchIgnoresAccents() {
        assertEquals("duc", LocketSendLists.plain("Đức"));
        assertTrue(LocketSendLists.plain("Nguyễn Thị Thu Hà").contains(LocketSendLists.plain("thu ha")));
    }
}
