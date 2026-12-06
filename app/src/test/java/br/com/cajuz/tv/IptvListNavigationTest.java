package br.com.cajuz.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class IptvListNavigationTest {
 @Test public void sourceBackUsesIdAndNotNameOrPosition() {
    IptvListNavigation n=new IptvListNavigation();
    n.open("list-b"); assertEquals(IptvListNavigation.TOGGLE,n.focus);
    assertTrue(n.back());assertEquals("source:list-b",n.focus);
    assertEquals(IptvListNavigation.Page.LIST,n.page);assertFalse(n.back());
 }
 @Test public void onlyDisablingLastActiveRequiresTheGuard(){
    assertFalse(IptvListNavigation.lastActive(true,2));assertFalse(IptvListNavigation.lastActive(false,1));
    assertTrue(IptvListNavigation.lastActive(true,1));
 }
 @Test public void confirmationStartsOnSafeActionAndBackRetainsSelection(){
    IptvListNavigation n=new IptvListNavigation();n.open("x");n.confirm(false);
    assertEquals("action:cancel",n.focus);
    assertTrue(n.back());assertEquals(IptvListNavigation.TOGGLE,n.focus);assertEquals("x",n.sourceId);
    n.confirm(true);assertTrue(n.back());assertEquals("action:remove",n.focus);
 }
 @Test public void successfulAddAndCancelHaveDistinctFocus(){
    IptvListNavigation n=new IptvListNavigation();n.add();assertTrue(n.back());assertEquals(IptvListNavigation.ADD,n.focus);
    n.add();n.imported("new");assertEquals("source:new",n.focus);
    n.guide();assertTrue(n.back());assertEquals(IptvListNavigation.SHARED,n.focus);
 }
 @Test public void removalRestoresNeighborOrAddsWhenEmpty(){
    IptvListNavigation n=new IptvListNavigation();n.open("first");n.confirm(true);n.removed("second");
    assertEquals("source:second",n.focus);
    n.open("second");n.confirm(true);n.removed(null);
    assertEquals(IptvListNavigation.ADD,n.focus);
 }
}
