package br.com.cajuz.tv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class VisibilityFocusTest {
    @Test public void retainsIdThroughReordering() {
        assertEquals(2,VisibilityFocus.restore(Arrays.asList("c","a","b"),"b",0));
    }
    @Test public void choosesAdjacentWhenFilteredOut(){
        assertEquals(1,VisibilityFocus.restore(Arrays.asList("a","c"),"b",1));
        assertEquals(0,VisibilityFocus.restore(Collections.singletonList("a"),"b",10));
    }
    @Test public void startsAtFirstOrUsesEmptyState(){
        assertEquals(0,VisibilityFocus.restore(Collections.singletonList("a"),null,-1));
        assertEquals(-1,VisibilityFocus.restore(Collections.emptyList(),"a",0));
    }
    @Test public void preservesIdentityWithLargeListAndSimilarNames(){
        ArrayList<String> keys=new ArrayList<>();
        for(int i=0;i<12000;i++)keys.add("channel:"+i);
        assertEquals(11987,VisibilityFocus.restore(keys,"channel:11987",12));
    }
}
