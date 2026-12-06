package br.com.cajuz.tv;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static br.com.cajuz.tv.ChannelGridNavigation.*;

public class ChannelGridNavigationTest {
    @Test public void entersAnIncompleteLastRowWithoutWrapping(){
        assertEquals(5,step(3,6,DOWN));
        assertEquals(5,step(5,6,RIGHT));
        assertEquals(1,step(5,6,UP));
        assertEquals(4,step(4,6,LEFT));
        assertEquals(-1,step(2,6,UP));
    }
    @Test public void retainsChannelIdentityOrSelectsNearestRemainingCard(){
        assertEquals(8,restore(2,8,12));
        assertEquals(3,restore(5,-1,4));
        assertEquals(-1,restore(3,-1,0));
        assertEquals(-1,restore(-1,0,1));
    }
}
