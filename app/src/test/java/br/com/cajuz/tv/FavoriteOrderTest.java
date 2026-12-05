package br.com.cajuz.tv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class FavoriteOrderTest {
    @Test public void newFavoritesFollowRankedOnes(){Map<String,String> p=new HashMap<>();p.put("b","0");assertEquals(Arrays.asList("b","a","c"),FavoriteOrder.ordered(Arrays.asList("a","b","c"),p,k->k));}
    @Test public void moveClampsAtEdges(){assertEquals(Arrays.asList("a","b"),FavoriteOrder.move(Arrays.asList("a","b"),"a",-1));assertEquals(Arrays.asList("b","a"),FavoriteOrder.move(Arrays.asList("a","b"),"b",-1));}
    @Test public void hiddenSlotSurvivesReordering(){Map<String,String> old=new LinkedHashMap<>();old.put("a","0");old.put("hidden","1");old.put("b","2");Map<String,String> r=FavoriteOrder.ranksAfterMove(old,Arrays.asList("a","b"),Arrays.asList("b","a"));assertEquals("0",r.get("b"));assertEquals("1",r.get("hidden"));assertEquals("2",r.get("a"));}
}