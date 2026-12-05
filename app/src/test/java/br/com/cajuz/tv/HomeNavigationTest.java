package br.com.cajuz.tv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class HomeNavigationTest {
    private Map<String,List<String>> rows(){Map<String,List<String>> m=new LinkedHashMap<>();m.put("header",Arrays.asList("search","profile"));m.put("hero",Collections.singletonList("player"));m.put("favorites",Arrays.asList("a","b","add"));m.put("apps",Arrays.asList("netflix","youtube","add"));m.put("watch",Collections.emptyList());m.put("tv",Arrays.asList("source","title"));m.put("movie",Collections.singletonList("source"));return m;}
    @Test public void verticalAndHorizontalAreIndependent(){HomeNavigation n=new HomeNavigation();n.sync(rows());assertEquals("hero",n.getRow());n.vertical(1);assertEquals("favorites",n.getRow());n.horizontal(1);assertEquals("b",n.getItem());n.vertical(1);assertEquals("apps",n.getRow());n.horizontal(1);n.vertical(1);assertEquals("tv",n.getRow());n.vertical(-1);assertEquals("youtube",n.getItem());n.vertical(-1);assertEquals("b",n.getItem());n.vertical(-1);n.vertical(-1);assertEquals("header",n.getRow());n.vertical(-1);assertEquals("header",n.getRow());}
    @Test public void emptyOrChangedRowsDoNotTrapFocus(){HomeNavigation n=new HomeNavigation();Map<String,List<String>> m=rows();n.sync(m);n.go("favorites");n.horizontal(1);m.put("favorites",Collections.singletonList("add"));n.sync(m);assertEquals("add",n.getItem());m.remove("favorites");n.sync(m);assertEquals("hero",n.getRow());n.vertical(1);assertEquals("apps",n.getRow());}
    @Test public void backToHeroPreservesLastCard(){HomeNavigation n=new HomeNavigation();n.sync(rows());n.go("apps");n.horizontal(1);n.go("hero");n.go("apps");assertEquals("youtube",n.getItem());}
}