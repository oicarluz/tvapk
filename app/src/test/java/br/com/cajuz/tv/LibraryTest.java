package br.com.cajuz.tv;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class LibraryTest {
    MainActivity.Channel channel(String source,String id,String name,String country){MainActivity.Channel c=new MainActivity.Channel();c.source=source;c.id=id;c.name=name;c.country=country;c.group="News";c.url="https://example.org/live.m3u8";return c;}
    @Test public void canonicalIdentitySharesValidTvIds(){assertEquals(ChannelIdentity.key(channel("a","Example.br","Example HD","BR")),ChannelIdentity.key(channel("b","example.br","Example FHD","BR")));}
    @Test public void namesAloneDoNotMergeProviders(){assertNotEquals(ChannelIdentity.key(channel("a","","Example","")),ChannelIdentity.key(channel("b","","Example","")));}
    @Test public void regionFeedsStayDistinct(){assertNotEquals(ChannelIdentity.key(channel("a","ExampleRecife.br","Example","BR")),ChannelIdentity.key(channel("a","ExampleSalvador.br","Example","BR")));}
    @Test public void globalHideAppliesAcrossLists(){MainActivity.Channel a=channel("a","Example.br","Example","BR"),b=channel("b","Example.br","Example","BR");assertTrue(Visibility.hidden(b,Collections.singleton(ChannelIdentity.key(a)),Collections.emptySet(),Collections.emptySet()));}
    @Test public void countryRulesApplyToNewChannels(){assertTrue(Visibility.hidden(channel("a","Example.br","Example","BR"),Collections.emptySet(),Collections.emptySet(),Collections.singleton("BR")));}
    @Test public void qualityRecognizesFullHdBeforeHd(){assertEquals(3,ChannelIdentity.quality(channel("a","","Example FHD","")));assertEquals(2,ChannelIdentity.quality(channel("a","","Example HD","")));assertEquals(0,ChannelIdentity.quality(channel("a","","Example","")));}
    @Test public void phoneUrlValidation(){assertFalse(PhoneSetup.validUrl(null));assertFalse(PhoneSetup.validUrl("file:///etc/passwd"));assertFalse(PhoneSetup.validUrl("https://"));assertTrue(PhoneSetup.validUrl("https://example.org/list.m3u"));}
    @Test public void parseMinimalPlaylist(){MainActivity.Parsed p=MainActivity.parse("#EXTM3U\n#EXTINF:-1 tvg-id=\"Example.br\" group-title=\"News\",Example HD\nhttps://example.org/one.m3u8\n","a","");assertEquals(1,p.channels.size());assertEquals("BR",p.channels.get(0).country);}
    @Test public void bulkHideAndRestoreKeepsUnselected(){
        MainActivity.Channel a=channel("a","Example.br","Example","BR"),b=channel("b","example.br","Example HD","BR"),c=channel("a","Other.br","Other","BR");
        HashSet<String> hidden=new HashSet<>(Arrays.asList(a.key(),b.stableKey(),ChannelIdentity.key(c)));
        Set<String> ids=Collections.singleton(ChannelIdentity.key(a));
        BulkVisibility.apply(hidden,Arrays.asList(a,b,c),ids,true);
        assertTrue(Visibility.hidden(b,hidden,Collections.emptySet(),Collections.emptySet()));
        BulkVisibility.apply(hidden,Arrays.asList(a,b,c),ids,false);
        assertFalse(Visibility.hidden(a,hidden,Collections.emptySet(),Collections.emptySet()));
        assertFalse(Visibility.hidden(b,hidden,Collections.emptySet(),Collections.emptySet()));
        assertTrue(Visibility.hidden(c,hidden,Collections.emptySet(),Collections.emptySet()));
    }
}