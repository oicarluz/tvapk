package br.com.cajuz.tv;
import java.util.*;
final class BulkVisibility {
    // One pass for restore, no repeated scans of the entire library.
    static void apply(Set<String> hidden,Iterable<MainActivity.Channel> all,Set<String> ids,boolean hide){
        if(hide){hidden.addAll(ids);return;}
        hidden.removeAll(ids);
        for(MainActivity.Channel c:all)if(ids.contains(ChannelIdentity.key(c))){hidden.remove(c.key());hidden.remove(c.stableKey());}
    }
}