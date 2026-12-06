package br.com.cajuz.tv;
import java.util.*;
import java.util.function.ToIntFunction;

/** Immutable index of enabled, visible, playable channels, prepared on the library worker. */
final class ChannelIndex {
    private final Map<String,List<MainActivity.Channel>> byIdentity=new HashMap<>();
    private final NavigableMap<Integer,MainActivity.Channel> numbers=new TreeMap<>();
    private final Map<String,MainActivity.Channel> representatives=new HashMap<>();
    final ChannelSearchIndex search;
    ChannelIndex(List<MainActivity.Channel> sources,List<MainActivity.Channel> collapsed,ToIntFunction<MainActivity.Channel> number){
        this(sources,collapsed,number,Collections.emptyMap());
    }
    ChannelIndex(List<MainActivity.Channel> sources,List<MainActivity.Channel> collapsed,ToIntFunction<MainActivity.Channel> number,Map<String,String> labels){
        search=new ChannelSearchIndex(sources,collapsed,number,labels);
        for(MainActivity.Channel c:sources)byIdentity.computeIfAbsent(ChannelIdentity.key(c),k->new ArrayList<>()).add(c);
        for(MainActivity.Channel c:collapsed){representatives.put(ChannelIdentity.key(c),c);int n=number.applyAsInt(c);if(n>0)numbers.putIfAbsent(n,c);}
    }
    static ChannelIndex empty(){return new ChannelIndex(Collections.emptyList(),Collections.emptyList(),c->0);}
    MainActivity.Channel byKey(String key){return representatives.get(key);}
    MainActivity.Channel byNumber(int number){return numbers.get(number);}
    MainActivity.Channel adjacent(int current,int direction){
        if(numbers.isEmpty())return null;
        Map.Entry<Integer,MainActivity.Channel> e=direction<0?numbers.lowerEntry(current):numbers.higherEntry(current);
        if(e==null)e=direction<0?numbers.lastEntry():numbers.firstEntry();
        return e.getValue();
    }
    List<MainActivity.Channel> alternatives(String key){List<MainActivity.Channel> options=byIdentity.get(key);return options==null?Collections.emptyList():new ArrayList<>(options);}
}