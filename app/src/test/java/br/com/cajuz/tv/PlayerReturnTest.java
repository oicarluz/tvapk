package br.com.cajuz.tv;

import org.junit.Test;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class PlayerReturnTest {
    @Test public void keepsExactFavoriteAfterReordering(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(Map.of("hero",List.of("player"),"favorites",List.of("fav:a","fav:b")));
        nav.restore("favorites","fav:b");
        PlayerReturn origin=PlayerReturn.home(nav.getRow(),nav.getItem());
        nav.sync(Map.of("hero",List.of("player"),"favorites",List.of("fav:b","fav:a")));
        nav.go("hero");
        assertTrue(origin.restoreHome(nav));
        assertEquals("favorites",nav.getRow());
        assertEquals("fav:b",nav.getItem());
    }
    @Test public void missingFavoriteNeverSelectsANeighbor(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(Map.of("hero",List.of("player"),"favorites",List.of("fav:a","fav-add")));
        assertFalse(PlayerReturn.home("favorites","fav:b").restoreHome(nav));
        assertEquals("hero",nav.getRow());
        assertEquals("player",nav.getItem());
    }
    @Test public void preservesSameResultByIdentityNotPosition(){
        PlayerReturn origin=PlayerReturn.overlay(true,"c",3);
        assertTrue(origin.sameOverlay(true));
        assertFalse(origin.sameOverlay(false));
        assertEquals(3,origin.header);
        assertEquals(2,PlayerReturn.exactIndex(origin.channelKey,List.of("a","b","c"),x->x));
        assertEquals(0,PlayerReturn.exactIndex(origin.channelKey,List.of("c","b","a"),x->x));
    }
    @Test public void missingOrEmptyResultsReturnToHeader(){
        PlayerReturn origin=PlayerReturn.overlay(false,"missing",0);
        assertTrue(origin.sameOverlay(false));
        assertEquals(-1,PlayerReturn.exactIndex(origin.channelKey,List.of("a","b"),x->x));
        assertEquals(-1,PlayerReturn.exactIndex(origin.channelKey,List.<String>of(),x->x));
        assertEquals(-1,PlayerReturn.exactIndex(null,List.of("a"),x->x));
    }
}
