package br.com.cajuz.tv;

import java.text.Normalizer;
import java.util.*;
import java.util.function.ToIntFunction;

/** Immutable search catalog built on the library worker; only active, visible channels enter it. */
final class ChannelSearchIndex {
    static final class Entry {
        final MainActivity.Channel channel;
        final String key, name, number, country, category;
        final Set<String> sources;
        Entry(MainActivity.Channel c, int n, Set<String> ids) {
            channel=c; key=ChannelIdentity.key(c); name=normalize(c.name);
            number=n>0?Integer.toString(n):"";
            country=Visibility.countryKey(c); category=Visibility.group(c);
            sources=Collections.unmodifiableSet(new HashSet<>(ids));
        }
    }
    final List<Entry> entries;
    final List<String> countries, categories, sources;
    private final Map<String,String> sourceNames;
    ChannelSearchIndex(List<MainActivity.Channel> raw,List<MainActivity.Channel> collapsed,ToIntFunction<MainActivity.Channel> number,Map<String,String> labels){
        Map<String,Set<String>> ids=new HashMap<>();
        for(MainActivity.Channel c:raw)ids.computeIfAbsent(ChannelIdentity.key(c),k->new HashSet<>()).add(c.source);
        ArrayList<Entry> rows=new ArrayList<>();
        TreeSet<String> cc=new TreeSet<>(),gg=new TreeSet<>(),ss=new TreeSet<>();
        for(MainActivity.Channel c:collapsed){
            Entry e=new Entry(c,number.applyAsInt(c),ids.getOrDefault(ChannelIdentity.key(c),Collections.singleton(c.source)));
            rows.add(e); cc.add(e.country);gg.add(e.category);ss.addAll(e.sources);
        }
        entries=Collections.unmodifiableList(rows);
        countries=Collections.unmodifiableList(new ArrayList<>(cc));
        categories=Collections.unmodifiableList(new ArrayList<>(gg));
        sourceNames=Collections.unmodifiableMap(new HashMap<>(labels));
        ArrayList<String> sorted=new ArrayList<>(ss);
        sorted.sort(Comparator.comparing(this::sourceLabel,String.CASE_INSENSITIVE_ORDER).thenComparing(Comparator.naturalOrder()));
        sources=Collections.unmodifiableList(sorted);
    }
    String sourceLabel(String id){return sourceNames.getOrDefault(id,id);}
    static String normalize(String s){
        return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).trim();
    }
    List<Entry> browseFavorites(String country,String category,String source,List<String> keys){
        List<Entry> visible=find("",country,category,source,true,new HashSet<>(keys));
        Map<String,Entry> byKey=new HashMap<>();
        for(Entry e:visible)byKey.put(e.key,e);
        ArrayList<Entry> ordered=new ArrayList<>();
        for(String key:keys){Entry e=byKey.remove(key);if(e!=null)ordered.add(e);}
        return ordered;
    }
    List<Entry> find(String query,String country,String category,String source,boolean onlyFavorites,Set<String> favorites){
        String q=normalize(query);
        boolean numeric=q.matches("[0-9]{1,6}");
        int n=numeric?ChannelNumbers.parse(q):0;
        String digits=n>0?Integer.toString(n):q;
        String[] terms=q.split("\\s+");
        ArrayList<Entry> exact=new ArrayList<>(),prefix=new ArrayList<>(),other=new ArrayList<>();
        for(Entry e:entries){
            if(onlyFavorites&&!favorites.contains(e.key))continue;
            if(!country.isEmpty()&&!country.equals(e.country))continue;
            if(!category.isEmpty()&&!category.equals(e.category))continue;
            if(!source.isEmpty()&&!e.sources.contains(source))continue;
            if(q.isEmpty()){other.add(e);continue;}
            if(e.name.equals(q)||(numeric&&e.number.equals(digits))){exact.add(e);continue;}
            if(e.name.startsWith(q)||(numeric&&e.number.startsWith(digits))){prefix.add(e);continue;}
            boolean all=true;for(String term:terms)if(!e.name.contains(term)){all=false;break;}
            if(all||(numeric&&e.number.contains(digits)))other.add(e);
        }
        exact.addAll(prefix);exact.addAll(other);return exact;
    }
}
