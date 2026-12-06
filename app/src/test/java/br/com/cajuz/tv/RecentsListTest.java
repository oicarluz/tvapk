package br.com.cajuz.tv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/**
 * Pure-logic tests for the Recents folder inside the All Apps drawer (M03).
 * No Android runtime is needed: RecentsList only reads HomeApps.Item fields
 * (package, kind), it never calls an Android API. The two-level focus
 * return the Sage reviews on the TCL — reopening moves the app to the top
 * without duplicating it, and the return selects it by package, not by
 * position — is covered here as ordering + indexOfPkg; the TV test in
 * ENTREGA.md covers it end to end.
 */
public class RecentsListTest {
    private static HomeApps.Item item(String pkg) {
        HomeApps.Item it = new HomeApps.Item();
        it.kind = HomeApps.APP; it.pkg = pkg; it.key = pkg; it.label = pkg;
        return it;
    }
    private static List<HomeApps.Item> items(String... pkgs) {
        List<HomeApps.Item> out = new ArrayList<>();
        for (String p : pkgs) out.add(item(p));
        return out;
    }
    private static List<String> pkgs(List<HomeApps.Item> list) {
        List<String> out = new ArrayList<>();
        for (HomeApps.Item it : list) out.add(it.pkg);
        return out;
    }

    @Test public void reopeningMovesToTopWithoutDuplicating() {
        // The Sage review case, at ordering level: A -> B -> A shows A, B — A on top, no repeat.
        // keys() stores newest first, so after A -> B -> A the file reads [A, B].
        assertEquals(Arrays.asList("a", "b"),
            pkgs(RecentsList.orderItems(Arrays.asList("a", "b"), items("a", "b"), null)));
        // A file that somehow still held a duplicate must not show it twice either.
        assertEquals(Arrays.asList("a", "b"),
            pkgs(RecentsList.orderItems(Arrays.asList("a", "b", "a"), items("a", "b"), null)));
        // Before the reopening: A -> B reads [B, A].
        assertEquals(Arrays.asList("b", "a"),
            pkgs(RecentsList.orderItems(Arrays.asList("b", "a"), items("a", "b"), null)));
    }
    @Test public void pinnedPkgGoesFirstBeforeItsWriteLands() {
        // A was just reopened from Recents; its async note() write may not be
        // in the file yet when the drawer reloads on return. The pin puts it
        // on top anyway; once the file catches up, keys() alone gives the same order.
        assertEquals(Arrays.asList("a", "b"),
            pkgs(RecentsList.orderItems(Arrays.asList("b"), items("a", "b"), "a")));
        // A pin that is not installed resolves to nothing and changes nothing.
        assertEquals(Arrays.asList("b"),
            pkgs(RecentsList.orderItems(Arrays.asList("b"), items("a", "b"), "gone")));
        assertEquals(Arrays.asList("b"),
            pkgs(RecentsList.orderItems(Arrays.asList("b"), items("a", "b"), null)));
    }
    @Test public void uninstalledPackagesAreSkipped() {
        assertEquals(Arrays.asList("b", "a"),
            pkgs(RecentsList.orderItems(Arrays.asList("gone", "b", "a"), items("a", "b"), null)));
        assertTrue(RecentsList.orderItems(Arrays.asList("gone"), items("a", "b"), null).isEmpty());
    }
    @Test public void cappedAtFortyLikeUpstream() {
        List<String> keys = new ArrayList<>();
        List<HomeApps.Item> all = new ArrayList<>();
        for (int i = 0; i < 45; i++) { keys.add("p" + i); all.add(item("p" + i)); }
        List<HomeApps.Item> out = RecentsList.orderItems(keys, all, null);
        assertEquals(RecentsList.MAX, out.size());
        assertEquals("p0", out.get(0).pkg);
        assertEquals("p39", out.get(39).pkg);
    }
    @Test public void indexOfPkgIsIdentityNotPosition() {
        // Level 2a of the focus return: after A moves to the top, the return
        // must find A at its new position (0), not at its old index (1).
        List<HomeApps.Item> before = items("a", "b");
        assertEquals(1, RecentsList.indexOfPkg(before, "b"));
        List<HomeApps.Item> after = RecentsList.orderItems(Arrays.asList("b", "a"), before, null);
        assertEquals(Arrays.asList("b", "a"), pkgs(after));
        assertEquals(0, RecentsList.indexOfPkg(after, "b"));
        assertEquals(1, RecentsList.indexOfPkg(after, "a"));
        assertEquals(-1, RecentsList.indexOfPkg(after, "gone"));
        assertEquals(-1, RecentsList.indexOfPkg(after, null));
    }
    @Test public void returnFocusFollowsPackageAfterReordering() {
        List<HomeApps.Item> recent = RecentsList.orderItems(Arrays.asList("a", "b"), items("a", "b"), "b");
        RecentsList.ReturnFocus target = RecentsList.returnFocus(recent, "a", 3);
        assertTrue(target.insideRecents);
        assertEquals("a", recent.get(target.index).pkg);
        assertEquals(1, target.index);
    }
    @Test public void returnFocusFromRemovedAppSelectsFolderNotOtherApp() {
        List<HomeApps.Item> recent = RecentsList.orderItems(Arrays.asList("a", "b"), items("b"), "a");
        assertEquals(Arrays.asList("b"), pkgs(recent));
        RecentsList.ReturnFocus target = RecentsList.returnFocus(recent, "a", 3);
        assertFalse(target.insideRecents);
        assertEquals(3, target.index);
    }
    @Test public void returnFocusFromEmptyRecentsStaysAtFolder() {
        RecentsList.ReturnFocus target = RecentsList.returnFocus(Collections.emptyList(), "a", 0);
        assertFalse(target.insideRecents);
        assertEquals(0, target.index);
    }
    @Test public void nullInputsAreSafe() {
        assertTrue(RecentsList.orderItems(null, null, null).isEmpty());
        assertTrue(RecentsList.orderItems(Arrays.asList("a"), null, "a").isEmpty());
        assertEquals(-1, RecentsList.indexOfPkg(null, "a"));
    }
}

