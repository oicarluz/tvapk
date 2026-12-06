package br.com.cajuz.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class CajuzVisualTokensTest {
    @Test public void nativeHomeColorsAreShared() {
        assertEquals(0xffebebf0, CajuzVisualTokens.of(true).base);
        assertEquals(0xff141416, CajuzVisualTokens.of(false).base);
        assertTrue(CajuzVisualTokens.of(true).light);
        assertFalse(CajuzVisualTokens.of(false).light);
    }
    @Test public void focusAndTextRemainLegibleInBothThemes() {
        for (boolean light:new boolean[]{true,false}) {
            CajuzVisualTokens.Palette p=CajuzVisualTokens.of(light);
            assertTrue(contrast(p.focusInk,p.focusFill)>=4.5);
            assertTrue(contrast(p.text,p.base)>=4.5);
            assertTrue(contrast(p.secondary,p.base)>=4.5);
            assertTrue(contrast(p.focusBorder,p.raised)>=3.0);
        }
    }
    private static double contrast(int a,int b) {
        double x=luminance(a),y=luminance(b);
        return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05);
    }
    private static double luminance(int c) {
        return .2126*linear((c>>>16)&255)+.7152*linear((c>>>8)&255)+.0722*linear(c&255);
    }
    private static double linear(int c) {
        double s=c/255.0;
        return s<=.04045?s/12.92:Math.pow((s+.055)/1.055,2.4);
    }
}
