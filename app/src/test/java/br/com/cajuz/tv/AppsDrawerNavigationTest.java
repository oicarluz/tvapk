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
    @Test public void moveStaysInsideRow() {
        // 12 items: rows of 5 / 5 / 2. Right from the last cell of row 0 stays put (no wrap).
        assertEquals(4, AppsDrawerNavigation.move(4, 1, 0, 12));
        assertEquals(3, AppsDrawerNavigation.move(4, -1, 0, 12));
        assertEquals(0, AppsDrawerNavigation.move(0, -1, 0, 12));
        assertEquals(6, AppsDrawerNavigation.move(5, 1, 0, 12));
    }
    @Test public void moveDownKeepsColumnAndClampsToLastItem() {
        assertEquals(10, AppsDrawerNavigation.move(5, 0, 1, 12)); // row 1 -> row 2, col 0
        assertEquals(11, AppsDrawerNavigation.move(6, 0, 1, 12)); // row 1 -> row 2, col 1
        assertEquals(11, AppsDrawerNavigation.move(9, 0, 1, 12)); // col 4 has no row-2 cell: clamps to last item
        assertEquals(9, AppsDrawerNavigation.move(4, 0, 1, 12));
        assertEquals(0, AppsDrawerNavigation.move(5, 0, -1, 12));
        assertEquals(10, AppsDrawerNavigation.move(10, 0, 1, 12)); // already on the last row
    }
    @Test public void topRowMovesOnlyAsFarAsNeeded() {
        // 20 items = 4 rows, 3 visible. Focus row 3 must scroll to topRow 1; row 2 stays at 1.
        assertEquals(0, AppsDrawerNavigation.topRow(0, 0, 20));
        assertEquals(0, AppsDrawerNavigation.topRow(10, 0, 20));
        assertEquals(1, AppsDrawerNavigation.topRow(15, 0, 20));
        assertEquals(1, AppsDrawerNavigation.topRow(10, 1, 20));
        assertEquals(0, AppsDrawerNavigation.topRow(2, 1, 20));
        assertEquals(0, AppsDrawerNavigation.topRow(5, 0, 12)); // 3 rows fit: never scrolls
        assertEquals(0, AppsDrawerNavigation.topRow(0, 0, 0));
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
        rows.put("apps", Arrays.asList("app:netflix", "app-all"));
        n.sync(rows);
        // Entry point 1: top shortcut "top:all".
        n.go("header"); n.horizontal(1);
        assertEquals("top:all", n.getItem());
        n.go("hero");
        n.restore("header", "top:all");
        assertEquals("header", n.getRow());
        assertEquals("top:all", n.getItem());
        // Entry point 2: the "Todos os apps" card.
        n.go("apps"); n.horizontal(1);
        assertEquals("app-all", n.getItem());
        n.go("header");
        n.restore("apps", "app-all");
        assertEquals("apps", n.getRow());
        assertEquals("app-all", n.getItem());
        // A stale origin (tile no longer on the Home) must not move focus anywhere.
        n.restore("apps", "app:removed");
        assertEquals("apps", n.getRow());
        assertEquals("app-all", n.getItem());
        n.restore("nope", "app-all");
        assertEquals("app-all", n.getItem());
    }
}
