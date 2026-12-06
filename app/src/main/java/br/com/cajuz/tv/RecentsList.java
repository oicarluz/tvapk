package br.com.cajuz.tv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * "Recentes" inside the All Apps drawer (M03, Option C of the audit): the apps
 * opened from Cajuz, newest first — nothing else. No own shortcut on the Home
 * (Carluz decision, 2026-12-05): the entry is the first cell of the drawer,
 * a Recents folder, and Back from it returns to the drawer root.
 *
 * Data: upstream Recent (file "recent-apps", max 40, one package a line),
 * read through the keys() accessor added by tools/prepare-launcher.py.
 * Recording is Recent.note(), already called by HomeApps.open() on every
 * successful open and by CajuzHome.openPackage()/openWatching(); since this
 * release note() records every Cajuz opening, whether or not the shelf
 * follows "Last opened first" (the shelf order itself still obeys
 * Prefs.shelfRecent()). No new permission, no ADB, no second store.
 *
 * This class is pure: no Android calls, no file access. It only turns the
 * recorded key order into the installed items the drawer can show, so the
 * ordering — including the A-B-A dedup the Sage reviews — is covered by
 * unit tests without a TV.
 *
 * Rules:
 * - pinPkg first: the app just opened from Recents, whose asynchronous
 *   note() write may not have landed yet when the drawer reloads on return.
 *   When the file catches up, the same order comes out of keys() alone.
 * - then the recorded keys, in order; a key with no installed item is
 *   skipped (uninstalled while away); a package appears once, at its
 *   newest position — reopening A moves A to the top without duplicating it.
 * - never more than MAX items (the same cap as upstream Recent).
 */
final class RecentsList {
    /** Key of the pseudo-folder cell that opens Recents at the head of the drawer. */
    static final String KEY = "cajuz-recents";
    /** Same cap as upstream Recent.MAX. */
    static final int MAX = 40;

    private RecentsList() {}

    static List<HomeApps.Item> orderItems(List<String> keys, List<HomeApps.Item> items, String pinPkg) {
        Map<String, HomeApps.Item> byPkg = new HashMap<>();
        if (items != null) {
            for (HomeApps.Item it : items) {
                if (it == null || it.pkg == null || it.kind != HomeApps.APP) continue;
                if (!byPkg.containsKey(it.pkg)) byPkg.put(it.pkg, it);
            }
        }
        List<HomeApps.Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        add(out, seen, byPkg, pinPkg);
        if (keys != null) {
            for (String key : keys) add(out, seen, byPkg, key);
        }
        return out;
    }

    private static void add(List<HomeApps.Item> out, Set<String> seen, Map<String, HomeApps.Item> byPkg, String pkg) {
        if (pkg == null || pkg.isEmpty() || out.size() >= MAX || !seen.add(pkg)) return;
        HomeApps.Item it = byPkg.get(pkg);
        if (it != null) out.add(it);
    }

    static final class ReturnFocus {
        final boolean insideRecents;
        final int index;

        private ReturnFocus(boolean insideRecents, int index) {
            this.insideRecents = insideRecents;
            this.index = index;
        }
    }

    /** Missing packages focus the folder on the drawer root, not a different app. */
    static ReturnFocus returnFocus(List<HomeApps.Item> items, String pkg, int folderIndex) {
        int appIndex = indexOfPkg(items, pkg);
        return appIndex >= 0 ? new ReturnFocus(true, appIndex) : new ReturnFocus(false, folderIndex);
    }

    /** Index of a package in a Recents list, or -1. Identity is the package, never the position. */
    static int indexOfPkg(List<HomeApps.Item> items, String pkg) {
        if (items == null || pkg == null) return -1;
        for (int i = 0; i < items.size(); i++) {
            HomeApps.Item it = items.get(i);
            if (it != null && pkg.equals(it.pkg)) return i;
        }
        return -1;
    }
}

