package br.com.cajuz.tv;

/** Direction policy for a bare fullscreen player. Menus consume their own navigation. */
final class LivePlayerKeys {
    enum Move { PREVIOUS, NEXT, FAVORITES, OPTIONS, CONTROLS, NONE }
    private LivePlayerKeys() {}
    static Move direction(int vertical, int horizontal, boolean live, boolean repeat) {
        if (repeat) return Move.NONE;
        if (!live) return vertical == 0 ? Move.NONE : Move.CONTROLS;
        if (vertical < 0) return Move.PREVIOUS;
        if (vertical > 0) return Move.NEXT;
        if (horizontal < 0) return Move.FAVORITES;
        if (horizontal > 0) return Move.OPTIONS;
        return Move.NONE;
    }
    static int initial(int size, int current) { return size == 0 ? -1 : Math.max(0, Math.min(size - 1, current)); }
    static int move(int size, int current, int delta) {
        return initial(size, initial(size, current) + delta);
    }
}
