package br.com.cajuz.tv;
import java.util.*;
final class BulkVisibility {
    // Explicit individual settings take precedence over country/category rules.
    static void apply(Set<String> hidden,Set<String> shown,Iterable<MainActivity.Channel> all,Set<String> ids,boolean hide){apply(hidden,all,ids,hide);if(hide)shown.removeAll(ids);else shown.addAll(ids);}
    static void inherit(Set<String> hidden,Set<String> shown,Iterable<MainActivity.Channel> all,Set<String> ids){apply(hidden,all,ids,false);shown.removeAll(ids);}
    // One pass for restore, no repeated scans of the entire library.
    static void apply(Set<String> hidden,Iterable<MainActivity.Channel> all,Set<String> ids,boolean hide){
        if(hide){hidden.addAll(ids);return;}
        hidden.removeAll(ids);
        for(MainActivity.Channel c:all)if(ids.contains(ChannelIdentity.key(c))){hidden.remove(c.key());hidden.remove(c.stableKey());}
    }
}