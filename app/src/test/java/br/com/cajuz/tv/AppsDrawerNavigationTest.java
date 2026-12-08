package br.com.cajuz.tv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/**
 * Pure-logic tests for the All Apps sheet. No Android runtime is needed:
 * AppsDrawerNavigation is pure functions and HomeNavigation.restore() is
 * plain state. The Sage acceptance test (focus back to the exact button
 * that opened the drawer, from both entry points) is covered at this
 * level by restoreToOriginReturnsExactTile; the TV test in ENTREGA.md
 * covers it end to end on the TCL.
 */
public class AppsDrawerNavigationTest {
    @Test public void sixColumnsStayInsideTheRow() {
        assertEquals(6, AppsDrawerNavigation.COLUMNS);
        assertEquals(3, AppsDrawerNavigation.rows(13));
        assertEquals(5, AppsDrawerNavigation.move(5, 1, 0, 13));
        assertEquals(4, AppsDrawerNavigation.move(5, -1, 0, 13));
        assertEquals(6, AppsDrawerNavigation.move(6, -1, 0, 13));
        assertEquals(7, AppsDrawerNavigation.move(6, 1, 0, 13));
    }
    @Test public void moveDownKeepsColumnAndClampsToLastItem() {
        assertEquals(12, AppsDrawerNavigation.move(6, 0, 1, 14));
        assertEquals(13, AppsDrawerNavigation.move(7, 0, 1, 14));
        assertEquals(13, AppsDrawerNavigation.move(11, 0, 1, 14));
        assertEquals(11, AppsDrawerNavigation.move(5, 0, 1, 14));
        assertEquals(0, AppsDrawerNavigation.move(6, 0, -1, 14));
        assertEquals(12, AppsDrawerNavigation.move(12, 0, 1, 14));
    }
    @Test public void topRowMovesOnlyAsFarAsNeeded() {
        // 25 items = 5 rows, 3 visible; row boundaries start at 6, 12, 18 and 24.
        assertEquals(0, AppsDrawerNavigation.topRow(0, 0, 25));
        assertEquals(0, AppsDrawerNavigation.topRow(12, 0, 25));
        assertEquals(1, AppsDrawerNavigation.topRow(18, 0, 25));
        assertEquals(2, AppsDrawerNavigation.topRow(24, 1, 25));
        assertEquals(1, AppsDrawerNavigation.topRow(12, 1, 25));
        assertEquals(0, AppsDrawerNavigation.topRow(2, 1, 25));
        assertEquals(0, AppsDrawerNavigation.topRow(5, 0, 18));
        assertEquals(0, AppsDrawerNavigation.topRow(0, 0, 0));
    }
    @Test public void menuReturnUsesIdentityAndRemovalClampsFallback() {
        assertEquals(0, AppsDrawerNavigation.restoreIndex(List.of("a","b","c"),"a",2));
        assertEquals(1, AppsDrawerNavigation.restoreIndex(List.of("c","b","a"),"b",2));
        assertEquals(1, AppsDrawerNavigation.restoreIndex(List.of("a","c"),"b",2));
        assertEquals(0, AppsDrawerNavigation.restoreIndex(List.of(),"b",5));
    }
    @Test public void emptyListIsSafe() {
        assertEquals(0, AppsDrawerNavigation.move(0, 1, 0, 0));
        assertEquals(0, AppsDrawerNavigation.clampIndex(7, 0));
        assertEquals(0, AppsDrawerNavigation.rows(0));
    }
    @Test public void restoreToOriginReturnsExactTile() {
        // The Sage acceptance criterion, at state level: closing the drawer
        // restores the exact tile that opened it, per entry point.
        HomeNavigation n = new HomeNavigation();
        Map<String, List<String>> rows = new LinkedHashMap<>();
        rows.put("header", Arrays.asList("search", "top:all", "settings"));
        rows.put("hero", Collections.singletonList("player"));
        rows.put("apps", Arrays.asList("app:netflix", "app:twitch"));
        rows.put("app-tools", Arrays.asList("app-add", "app-all"));
        n.sync(rows);
        // Entry point 1: top shortcut "top:all".
        n.go("header"); n.horizontal(1);
        assertEquals("top:all", n.getItem());
        n.go("hero");
        n.restore("header", "top:all");
        assertEquals("header", n.getRow());
        assertEquals("top:all", n.getItem());
        // Entry point 2: the "Todos os apps" card.
        n.go("app-tools"); n.horizontal(1);
        assertEquals("app-all", n.getItem());
        n.go("header");
        n.restore("app-tools", "app-all");
        assertEquals("app-tools", n.getRow());
        assertEquals("app-all", n.getItem());
        // A stale origin (tile no longer on the Home) must not move focus anywhere.
        n.restore("apps", "app:removed");
        assertEquals("app-tools", n.getRow());
        assertEquals("app-all", n.getItem());
        n.restore("nope", "app-all");
        assertEquals("app-all", n.getItem());
    }
}
