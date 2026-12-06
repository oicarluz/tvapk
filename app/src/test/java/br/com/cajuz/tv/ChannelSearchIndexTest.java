package br.com.cajuz.tv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ChannelSearchIndexTest {
    private MainActivity.Channel channel(String name,String id,String source,int n,String country,String group){
        MainActivity.Channel c=new MainActivity.Channel();c.name=name;c.id=id;c.source=source;c.number=n;c.country=country;c.group=group;return c;
    }
    @Test public void searchSupportsAccentsNumbersAndFilters(){
        MainActivity.Channel a=channel("Notícias Brasil","news.br","one",10245,"BR","News");
        MainActivity.Channel b=channel("Notícias Mundo","world.us","two",10246,"US","News");
        MainActivity.Channel alternative=channel("Notícias Brasil","news.br","two",10245,"BR","News");
        ChannelSearchIndex index=new ChannelSearchIndex(Arrays.asList(a,b,alternative),Arrays.asList(a,b),c->c.number,Collections.singletonMap("two","Internacional"));
        assertEquals(2,index.find("noticias","","","",false,Collections.emptySet()).size());
        assertSame(a,index.find("10245","","","",false,Collections.emptySet()).get(0).channel);
        assertEquals(2,index.find("1024","","","",false,Collections.emptySet()).size());
        assertEquals(1,index.find("","BR","News","two",true,Collections.singleton(ChannelIdentity.key(a))).size());
        assertEquals("Internacional",index.sourceLabel("two"));
        assertTrue(index.find("","US","","one",false,Collections.emptySet()).isEmpty());
    }
    @Test public void twelveThousandEntriesRemainSearchable(){
        ArrayList<MainActivity.Channel> channels=new ArrayList<>();
        for(int i=1;i<=12000;i++)channels.add(channel("Canal "+i,"channel"+i+".br","one",i,"BR","TV"));
        ChannelSearchIndex index=new ChannelSearchIndex(channels,channels,c->c.number,Collections.emptyMap());
        assertEquals(12000,index.find("","","","",false,Collections.emptySet()).size());
        assertEquals("12000",index.find("12000","","","",false,Collections.emptySet()).get(0).number);
    }
}
