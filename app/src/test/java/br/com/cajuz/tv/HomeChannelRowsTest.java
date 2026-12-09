package br.com.cajuz.tv;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class HomeChannelRowsTest {
    private static Map<String,List<String>> rows(String... keys){
        Map<String,List<String>> rows=new LinkedHashMap<>();
        rows.put("hero",List.of("player"));
        rows.put("apps",List.of("app-a","app-b","app-c","app-d"));
        rows.put("favorites",Arrays.asList(keys));
        return rows;
    }

    @Test public void sectionsNeverShareALineAndTheRightEdgeIsLastRealTile(){
        HomeChannelRows layout=new HomeChannelRows(10,5);
        assertEquals(4,layout.rows);
        assertEquals(2,layout.otherFirstRow);
        assertEquals(5,layout.end(1));
        assertEquals(5,layout.start(2));
        assertEquals(6,layout.vertical(4,1));
        assertEquals(4,layout.vertical(7,-1));
        assertFalse(layout.atRightEdge(3));
        assertTrue(layout.atRightEdge(4));
        assertTrue(layout.atRightEdge(7));
        assertTrue(layout.atRightEdge(9));
        assertFalse(layout.atRightEdge(-1));
    }

    @Test public void downFromLastFavoriteRowToAllChannelsAndLeftStillCrosses(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(rows("A","B","C","D","fav-add","E","F","G","H"),5);
        assertTrue(nav.restoreExact("favorites","D"));
        assertFalse(nav.atChannelRightEdge());
        nav.horizontal(1);
        assertEquals("fav-add",nav.getItem());
        assertTrue(nav.atChannelRightEdge());
        nav.horizontal(1);
        assertEquals("fav-add",nav.getItem());
        nav.vertical(1);
        assertEquals("F",nav.getItem());
        nav.horizontal(-1);
        nav.horizontal(-1);
        assertFalse(nav.getRow().equals("favorites"));
    }

    @Test public void hidingLastFavoriteSelectsFirstOfOtherChannels(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(rows("A","B","fav-add","C","D"),3);
        nav.restore("favorites","B");
        nav.sync(rows("A","fav-add","C","D"),2);
        assertEquals("C",nav.getItem());
    }

    @Test public void hidingLastChannelClampsToRemainingTile(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(rows("A","fav-add","B","C"),2);
        nav.restore("favorites","C");
        nav.sync(rows("A","fav-add","B"),2);
        assertEquals("B",nav.getItem());
    }

    @Test public void anchorRestoresIdentityEvenWhenChannelMovesToAnotherSection(){
        HomeNavigation nav=new HomeNavigation();
        nav.sync(rows("A","fav-add","B","C","D","E"),2);
        nav.restore("favorites","D");
        HomeNavigation.ChannelAnchor anchor=nav.rememberChannelAnchor();
        nav.sync(rows("A","D","fav-add","B","C","E"),3);
        nav.restoreChannelAnchor(anchor);
        assertEquals("D",nav.getItem());
        assertEquals(0,nav.getFavoritesTopRow());
    }

    @Test public void largeLibraryScrollsAndKeepsAnchorAtSameVisualSlot(){
        HomeNavigation nav=new HomeNavigation();
        Map<String,List<String>> input=rows("AB","fav-add");
        List<String> ids=new ArrayList<>(input.get("favorites"));
        for(int i=0;i<4500;i++)ids.add("C"+i);
        input.put("favorites",ids);
        nav.sync(input,2);
        assertTrue(nav.restoreExact("favorites","C3000"));
        int top=nav.getFavoritesTopRow();
        assertTrue(top>900);
        HomeNavigation.ChannelAnchor anchor=nav.rememberChannelAnchor();
        List<String> reshuffled=new ArrayList<>(ids);
        reshuffled.addAll(2,List.of("X","Y","Z"));
        input.put("favorites",reshuffled);
        nav.sync(input,2);
        nav.restoreChannelAnchor(anchor);
        assertEquals("C3000",nav.getItem());
        assertEquals(top+1,nav.getFavoritesTopRow());
    }
}
