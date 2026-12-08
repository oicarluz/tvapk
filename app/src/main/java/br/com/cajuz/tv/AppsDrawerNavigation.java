package br.com.cajuz.tv;

/**
 * Pure D-pad logic for the All Apps sheet ("gaveta"), copied from the
 * original Free My TV HomeView sheet behaviour (commit eb943afe):
 *
 * <ul>
 *   <li>Grid: {@value #COLUMNS} columns, {@value #VISIBLE_ROWS} visible rows.</li>
 *   <li>Left/right stay inside the current row (no wrap to the next row).</li>
 *   <li>Up/down keep the column and clamp to the last item of the target row.</li>
 *   <li>The scroll offset ({@code topRow}) only moves enough to keep the
 *       focused row visible, exactly like HomeView.retargetGrid().</li>
 * </ul>
 *
 * No Android dependency: every method is a pure function of its arguments,
 * so the whole navigation is covered by unit tests without a TV.
 * The Compose sheet (AppsDrawer.kt) and TvHomeView keep the mutable state
 * ({@code selected} / {@code topRow}) as Compose state; this class only
 * computes the next values.
 */
final class AppsDrawerNavigation {
    static final int COLUMNS = 6, VISIBLE_ROWS = 3;

    private AppsDrawerNavigation() {}

    /** Resolve a returning app or folder by identity; following removal, keep the nearest slot. */
    static int restoreIndex(java.util.List<String> keys, String identity, int fallback) {
        int index=identity==null?-1:keys.indexOf(identity);
        return index>=0?index:clampIndex(fallback,keys.size());
    }

    static int rows(int size) {
        if (size <= 0) return 0;
        return (size + COLUMNS - 1) / COLUMNS;
    }

    static int clampIndex(int index, int size) {
        if (size <= 0) return 0;
        return Math.max(0, Math.min(size - 1, index));
    }

    /**
     * Next focused index after a D-pad move, mirroring HomeView.moveGrid().
     * Returns {@code index} unchanged when the move is not possible
     * (edge of the grid), so the caller can tell "no movement" from a move.
     */
    static int move(int index, int dx, int dy, int size) {
        if (size <= 0) return 0;
        int current = clampIndex(index, size);
        int row = current / COLUMNS, col = current % COLUMNS;
        int next = current;
        if (dx != 0) {
            int candidate = current + dx;
            if (candidate >= 0 && candidate < size && candidate / COLUMNS == row) next = candidate;
        } else if (dy != 0) {
            int targetRow = row + dy;
            int totalRows = rows(size);
            if (targetRow >= 0 && targetRow < totalRows) {
                next = Math.min(size - 1, targetRow * COLUMNS + col);
            }
        }
        return next;
    }

    /**
     * Scroll offset (first visible row) that keeps {@code index} visible,
     * mirroring HomeView.retargetGrid(): move only as far as needed.
     */
    static int topRow(int index, int topRow, int size) {
        int totalRows = rows(size);
        if (totalRows <= VISIBLE_ROWS) return 0;
        int row = clampIndex(index, size) / COLUMNS;
        int top = topRow;
        if (row < top) top = row;
        else if (row > top + VISIBLE_ROWS - 1) top = row - VISIBLE_ROWS + 1;
        return Math.max(0, Math.min(totalRows - VISIBLE_ROWS, top));
    }
}
