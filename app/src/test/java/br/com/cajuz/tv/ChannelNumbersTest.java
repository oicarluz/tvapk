package br.com.cajuz.tv;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ChannelNumbersTest {
 @Test public void preferredNumbersReservedFirst(){Map<String,Integer> want=new LinkedHashMap<>();want.put("a",0);want.put("b",1);want.put("c",1);Map<String,String> r=ChannelNumbers.assign(Collections.emptyMap(),want);assertEquals("1",r.get("b"));assertEquals("2",r.get("a"));assertEquals("3",r.get("c"));}
 @Test public void hiddenNumbersStayReserved(){Map<String,String> old=new HashMap<>();old.put("hidden","1");old.put("visible","8");Map<String,Integer> want=new LinkedHashMap<>();want.put("new",1);want.put("visible",2);Map<String,String> r=ChannelNumbers.assign(old,want);assertEquals("1",r.get("hidden"));assertEquals("8",r.get("visible"));assertEquals("2",r.get("new"));}
 @Test public void validatesInput(){assertEquals(0,ChannelNumbers.parse("12.1"));assertEquals(0,ChannelNumbers.parse("0"));assertEquals(42,ChannelNumbers.parse("0042"));}
}