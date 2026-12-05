package br.com.cajuz.tv;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;
public class PlaybackPolicyTest {
    @Test public void restoresVisibleLastChannel(){
        assertEquals("b",PlaybackPolicy.startup(Arrays.asList("a","b"),Arrays.asList("a"),"b",x->x));
    }
    @Test public void neverRestoresHiddenChannel(){
        assertEquals("b",PlaybackPolicy.startup(Arrays.asList("a","b"),Arrays.asList("hidden","b"),"hidden",x->x));
    }
    @Test public void fallsBackToFirstVisibleAndEmpty(){
        assertEquals("a",PlaybackPolicy.startup(Arrays.asList("a","b"),Collections.emptyList(),"missing",x->x));
        assertNull(PlaybackPolicy.startup(Collections.<String>emptyList(),Arrays.asList("b"),"b",x->x));
    }
    @Test public void boundedFailover(){
        assertTrue(PlaybackPolicy.nextSource(true,0,2));
        assertFalse(PlaybackPolicy.nextSource(true,1,2));
        assertFalse(PlaybackPolicy.nextSource(true,3,99));
        assertFalse(PlaybackPolicy.nextSource(false,0,2));
    }
    @Test public void reconnectOnlyFromOffline(){
        assertTrue(PlaybackPolicy.reconnect(true,PlaybackPolicy.State.OFFLINE,false));
        assertFalse(PlaybackPolicy.reconnect(false,PlaybackPolicy.State.OFFLINE,false));
        assertFalse(PlaybackPolicy.reconnect(true,PlaybackPolicy.State.OFFLINE,true));
        assertFalse(PlaybackPolicy.reconnect(true,PlaybackPolicy.State.FAILED,false));
    }
}