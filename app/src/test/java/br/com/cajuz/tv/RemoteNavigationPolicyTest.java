package br.com.cajuz.tv;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class RemoteNavigationPolicyTest {
 @Test public void onlyLatestFocusCanTune(){RemoteNavigationPolicy p=new RemoteNavigationPolicy();long a=p.focus("a"),b=p.focus("b");assertFalse(p.accept(a,"a"));assertTrue(p.accept(b,"b"));p.cancel();assertFalse(p.accept(b,"b"));}
 @Test public void utilityTileNeverTunes(){RemoteNavigationPolicy p=new RemoteNavigationPolicy();long a=p.focus(null);assertFalse(p.accept(a,""));}
 @Test public void numericBufferBounded(){assertEquals("0012",RemoteNavigationPolicy.appendDigit("001",2));assertEquals("7",RemoteNavigationPolicy.appendDigit("123456",7));assertEquals("12",RemoteNavigationPolicy.appendDigit("12",10));}
 @Test public void channelStepWrapsAndSkipsMissingNumbers(){List<Integer> ns=Arrays.asList(2,9,42);assertEquals(9,RemoteNavigationPolicy.adjacent(ns,2,1));assertEquals(2,RemoteNavigationPolicy.adjacent(ns,42,1));assertEquals(42,RemoteNavigationPolicy.adjacent(ns,2,-1));assertEquals(9,RemoteNavigationPolicy.adjacent(ns,10,-1));assertEquals(42,RemoteNavigationPolicy.adjacent(ns,10,1));assertEquals(0,RemoteNavigationPolicy.adjacent(Collections.emptyList(),1,1));}
}