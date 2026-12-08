package br.com.cajuz.tv;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class HomeNavigationTest {
    private Map<String,List<String>> rows(int channelCount,int appCount){
        Map<String,List<String>> rows=new LinkedHashMap<>();
        rows.put("header",List.of("search","profile"));
        rows.put("hero",List.of("player"));
        rows.put("app-tools",List.of("pin","drawer"));
        List<String> apps=new ArrayList<>(),favorites=new ArrayList<>();
        for(int i=0;i<appCount;i++)apps.add(i==7?"Twitch":"app:"+i);
        for(int i=0;i<channelCount;i++)favorites.add("fav:"+i);
        rows.put("apps",apps);
        rows.put("favorites",favorites);
        return rows;
    }
    private HomeNavigation create(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(rows(60,12));
        return nav;
    }
    @Test public void playerEntersFavoritesWithoutLosingReturnPath(){
        HomeNavigation nav=create();
        nav.horizontal(1);
        assertEquals("favorites",nav.getRow());
        assertEquals("fav:3",nav.getItem());
        nav.horizontal(-1);
        assertEquals("hero",nav.getRow());
        assertEquals("player",nav.getItem());
    }
    @Test public void immediateReversalReturnsToExactPinnedAppAndSecondRow(){
        HomeNavigation nav=create();
        nav.restore("apps","Twitch");
        nav.horizontal(1);
        assertEquals("favorites",nav.getRow());
        assertEquals("fav:15",nav.getItem());
        nav.horizontal(-1);
        assertEquals("apps",nav.getRow());
        assertEquals("Twitch",nav.getItem());
    }
    @Test public void movingWithinFavoritesDiscardsOriginalCrossing(){
        HomeNavigation nav=create();
        nav.restore("apps","Twitch");
        nav.horizontal(1);
        nav.vertical(-1);
        nav.horizontal(-1);
        assertEquals("apps",nav.getRow());
        assertEquals("app:3",nav.getItem());
        nav.horizontal(1);
        assertEquals("fav:12",nav.getItem());
    }
    @Test public void movingWithinTargetGridHorizontallyAlsoDiscardCrossing(){
        HomeNavigation nav=create();
        nav.restore("apps","Twitch");
        nav.horizontal(1);
        nav.horizontal(1);
        assertEquals("fav:16",nav.getItem());
        nav.horizontal(-1);
        assertEquals("fav:15",nav.getItem());
        nav.vertical(-1);
        nav.horizontal(-1);
        assertEquals("app:3",nav.getItem());
    }
    @Test public void returnsToClosestVisibleAppRowAfterGridScroll(){
        HomeNavigation nav=create();
        nav.restore("favorites","fav:48");
        assertTrue(nav.getFavoritesTopRow()>0);
        int before=nav.getFavoritesTopRow();
        nav.horizontal(-1);
        assertEquals("apps",nav.getRow());
        assertEquals("Twitch",nav.getItem());
        nav.horizontal(1);
        assertEquals("fav:48",nav.getItem());
        assertEquals(before,nav.getFavoritesTopRow());
        nav.vertical(-1);
        assertEquals("fav:45",nav.getItem());
    }
    @Test public void appGridNeverWrapsAtLeftEdgeAndClampsPartialBottomRow(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(rows(60,11));
        nav.restore("apps","Twitch");
        nav.vertical(1);
        assertEquals("app:10",nav.getItem());
        nav.restore("apps","app:4");
        nav.horizontal(-1);
        assertEquals("app:4",nav.getItem());
    }
    @Test public void emptyPanelsAndStaleCrossingDoNotTrapFocus(){
        HomeNavigation nav=create();
        nav.restore("apps","Twitch");
        nav.horizontal(1);
        nav.sync(rows(0,7));
        assertEquals("hero",nav.getRow());
        nav.horizontal(1);
        assertEquals("hero",nav.getRow());
        nav.vertical(1);
        assertEquals("app-tools",nav.getRow());
        nav.sync(rows(0,0));
        nav.vertical(1);
        assertEquals("app-tools",nav.getRow());
        nav.vertical(-1);
        assertEquals("hero",nav.getRow());
    }
    private Map<String,List<String>> compactFavorites(int count,int appCount){
        Map<String,List<String>> fixture=rows(count,appCount);
        fixture.get("favorites").add("fav-add");
        return fixture;
    }
    @Test public void removalInSameSlotKeepsOneShotReturnToOriginalApp(){
        HomeNavigation nav=new HomeNavigation();
        nav.setGeometry(HomeLayout.calculate(1280,720,true));
        nav.sync(compactFavorites(4,12));
        nav.restore("apps","app:11");
        nav.horizontal(1);
        assertEquals("fav:3",nav.getItem());
        nav.sync(compactFavorites(3,12));
        assertEquals("fav-add",nav.getItem());
        nav.horizontal(-1);
        assertEquals("app:11",nav.getItem());
        assertFalse(nav.isRailOpen());
        nav.horizontal(-1);
        assertEquals("app:10",nav.getItem());
    }
    @Test public void replacementDoesNotOverridePurposefulMovement(){
        HomeNavigation nav=new HomeNavigation();
        nav.setGeometry(HomeLayout.calculate(1280,720,true));
        nav.sync(compactFavorites(4,12));
        nav.restore("apps","app:11");
        nav.horizontal(1);
        nav.sync(compactFavorites(3,12));
        nav.vertical(-1);
        assertEquals("fav:0",nav.getItem());
        nav.horizontal(-1);
        assertEquals("hero",nav.getRow());
    }
    @Test public void replacementCannotReturnToRemovedApp(){
        HomeNavigation nav=new HomeNavigation();
        nav.setGeometry(HomeLayout.calculate(1280,720,true));
        nav.sync(compactFavorites(4,12));
        nav.restore("apps","app:11");
        nav.horizontal(1);
        nav.sync(compactFavorites(3,11));
        assertEquals("fav-add",nav.getItem());
        nav.horizontal(-1);
        assertEquals("hero",nav.getRow());
    }
    @Test public void railOpensOnlyFromLeftEdgeAndReturnsToSameApp(){
        HomeNavigation nav=create();
        nav.setGeometry(HomeLayout.calculate(1280,720,true));
        nav.restore("apps","app:5");
        nav.horizontal(-1);
        assertEquals("app:4",nav.getItem());
        assertFalse(nav.isRailOpen());
        nav.horizontal(-1);
        assertTrue(nav.isRailOpen());
        assertEquals("search",nav.getItem());
        nav.vertical(1);
        assertEquals("profile",nav.getItem());
        nav.horizontal(1);
        assertFalse(nav.isRailOpen());
        assertEquals("apps",nav.getRow());
        assertEquals("app:4",nav.getItem());
    }
    @Test public void railBackCanRestorePlayerAndFallsBackIfAppDisappears(){
        HomeNavigation nav=create();
        nav.setGeometry(HomeLayout.calculate(1280,720,true));
        nav.horizontal(-1);
        assertTrue(nav.closeRail());
        assertEquals("player",nav.getItem());
        nav.restore("apps","app:8");
        nav.horizontal(-1);
        nav.sync(rows(60,7));
        assertTrue(nav.closeRail());
        assertEquals("player",nav.getItem());
    }
    @Test public void upDoesNotFocusTheHiddenRailAndChannelsStillReturnToExactApp(){
        HomeNavigation nav=create();
        nav.setGeometry(HomeLayout.calculate(1280,720,true));
        nav.vertical(-1);
        assertEquals("player",nav.getItem());
        nav.restore("favorites","fav:0");
        nav.vertical(-1);
        assertEquals("fav:0",nav.getItem());
        nav.restore("apps","Twitch");
        nav.horizontal(1);
        assertEquals("favorites",nav.getRow());
        nav.horizontal(-1);
        assertEquals("Twitch",nav.getItem());
        assertFalse(nav.isRailOpen());
    }
}
