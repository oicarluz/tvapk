package br.com.cajuz.tv;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static br.com.cajuz.tv.LivePlayerKeys.Move.*;

public class LivePlayerKeysTest {
    @Test public void bareLivePlayerFollowsRemoteMap() {
        assertEquals(PREVIOUS, LivePlayerKeys.direction(-1, 0, true, false));
        assertEquals(NEXT, LivePlayerKeys.direction(1, 0, true, false));
        assertEquals(FAVORITES, LivePlayerKeys.direction(0, -1, true, false));
        assertEquals(OPTIONS, LivePlayerKeys.direction(0, 1, true, false));
    }
    @Test public void repeatCannotRapidlyZapOrReopenPanels() {
        for (int d : new int[]{-1,1}) {
            assertEquals(NONE, LivePlayerKeys.direction(d, 0, true, true));
            assertEquals(NONE, LivePlayerKeys.direction(0, d, true, true));
        }
    }
    @Test public void vodKeepsControlsWithoutChannelOperations() {
        assertEquals(CONTROLS, LivePlayerKeys.direction(1, 0, false, false));
        assertEquals(NONE, LivePlayerKeys.direction(0, -1, false, false));
    }
    @Test public void panelNeverSelectsEmptyOrOutOfBounds() {
        assertEquals(-1, LivePlayerKeys.initial(0, 0));
        assertEquals(-1, LivePlayerKeys.move(0, -1, 1));
        assertEquals(0, LivePlayerKeys.initial(2, -1));
        assertEquals(1, LivePlayerKeys.initial(2, 9));
        assertEquals(0, LivePlayerKeys.move(2, 0, -1));
        assertEquals(1, LivePlayerKeys.move(2, 1, 1));
    }
}
