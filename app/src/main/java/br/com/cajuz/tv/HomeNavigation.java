package br.com.cajuz.tv;
import java.util.*;
/** Deterministic D-pad state; independent of Compose/PlayerView focus traversal. */
public final class HomeNavigation {
    private final LinkedHashMap<String,List<String>> rows=new LinkedHashMap<>();
    private final Map<String,String> last=new HashMap<>();
    private String row="hero";
    public String getRow(){return row;}
    public String getItem(){return last.getOrDefault(row,"");}
    public void sync(Map<String,List<String>> ordered){
        Map<String,List<String>> previous=new LinkedHashMap<>(rows);
        rows.clear();
        for(Map.Entry<String,List<String>> e:ordered.entrySet())if(!e.getValue().isEmpty()){
            List<String> items=new ArrayList<>(e.getValue());rows.put(e.getKey(),items);
            if(!items.contains(last.get(e.getKey()))){List<String> old=previous.get(e.getKey());int i=old==null?0:old.indexOf(last.get(e.getKey()));last.put(e.getKey(),items.get(Math.max(0,Math.min(items.size()-1,i))));}
        }
        if(!rows.containsKey(row))row=rows.containsKey("hero")?"hero":rows.keySet().stream().findFirst().orElse("hero");
    }
    public void go(String next){if(rows.containsKey(next))row=next;}
    /** Return focus to an exact saved tile (drawer origin). Ignores stale origins. */
    public void restore(String row,String item){restoreExact(row,item);}
    public boolean restoreExact(String row,String item){
        if(row==null||item==null)return false;
        List<String> items=rows.get(row);
        if(items==null||!items.contains(item))return false;
        this.row=row;last.put(row,item);return true;
    }
    public void vertical(int delta){List<String> keys=new ArrayList<>(rows.keySet());int index=keys.indexOf(row);int next=index+delta;if(index>=0&&next>=0&&next<keys.size())row=keys.get(next);}
    public void horizontal(int delta){List<String> items=rows.get(row);if(items==null||items.isEmpty())return;int index=items.indexOf(getItem());int next=Math.max(0,Math.min(items.size()-1,index+delta));last.put(row,items.get(next));}
}