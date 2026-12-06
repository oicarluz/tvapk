package br.com.cajuz.tv;

/** Shared neutral HomeView palette. Progress and live colors are semantic, not theme selectors. */
final class CajuzVisualTokens {
    private CajuzVisualTokens() {}
    static final int RADIUS_DP = 12, PLAYER_RADIUS_DP = 16, FOCUS_STROKE_DP = 2;
    static final int LIVE = 0xffe5484d;
    static final Palette LIGHT = new Palette(true, 0xffebebf0, 0xffffffff, 0xffd1d1d6,
        0xff1d1d1f, 0xff6e6e73, 0xff267c51, 0xcfffffff, 0xbfffffff, 0x50ffffff,
        0xff1c1c1e, 0xffffffff, 0xff1c1c1e, 0xffd1d1d6, 0xffffffff, 0xffe3e3e8);
    static final Palette DARK = new Palette(false, 0xff141416, 0xff272729, 0xff3a3a3c,
        0xfff5f5f7, 0xffababaf, 0xff65d89a, 0xff303032, 0xff242426, 0x33ffffff,
        0xffffffff, 0xffffffff, 0xff1c1c1e, 0xff404043, 0xff111113, 0xff343437);
    static Palette of(boolean light) { return light ? LIGHT : DARK; }
    static final class Palette {
        final boolean light;
        final int base, panel, raised, text, secondary, accent, glassTop, glassBottom, edge;
        final int focusBorder, focusFill, focusInk, track, tint, selectedPanel;
        Palette(boolean light, int base, int panel, int raised, int text, int secondary, int accent,
                int glassTop, int glassBottom, int edge, int focusBorder, int focusFill,
                int focusInk, int track, int tint, int selectedPanel) {
            this.light=light; this.base=base; this.panel=panel; this.raised=raised;
            this.text=text; this.secondary=secondary; this.accent=accent;
            this.glassTop=glassTop; this.glassBottom=glassBottom; this.edge=edge;
            this.focusBorder=focusBorder; this.focusFill=focusFill; this.focusInk=focusInk;
            this.track=track; this.tint=tint; this.selectedPanel=selectedPanel;
        }
    }
}
