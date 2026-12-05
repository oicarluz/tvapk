package br.com.cajuz.tv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class ChannelIndexTest {
 MainActivity.Channel c(String id,int n,String src){MainActivity.Channel c=new MainActivity.Channel();c.id=id;c.name=id;c.source=src;c.number=n;return c;}
 @Test public void numericLookupAndWrap(){MainActivity.Channel a=c("a.br",1,"a"),b=c("b.us",11800,"b");ChannelIndex i=new ChannelIndex(Arrays.asList(a,b),Arrays.asList(a,b),v->v.number);assertSame(b,i.byNumber(11800));assertSame(a,i.adjacent(11800,1));assertSame(b,i.adjacent(1,-1));assertNull(i.byNumber(2));}
 @Test public void allVisibleAlternativesShareIdentity(){MainActivity.Channel a=c("a.br",1,"a"),b=c("a.br",1,"b");ChannelIndex i=new ChannelIndex(Arrays.asList(a,b),Collections.singletonList(a),v->v.number);assertEquals(2,i.alternatives(ChannelIdentity.key(a)).size());assertSame(a,i.byKey(ChannelIdentity.key(a)));assertTrue(i.alternatives("absent").isEmpty());}
 @Test public void indexHandlesLargeLibrary(){List<MainActivity.Channel> items=new ArrayList<>();for(int n=1;n<=12000;n++)items.add(c("channel"+n+".us",n,"global"));ChannelIndex i=new ChannelIndex(items,items,v->v.number);assertEquals(11800,i.byNumber(11800).number);assertEquals(11801,i.adjacent(11800,1).number);assertEquals(1,i.adjacent(12000,1).number);}
}