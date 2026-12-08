package br.com.cajuz.tv;

import java.util.*;

/** Logical TV focus and favorites viewport are independent of Compose and PlayerView. */
public final class HomeNavigation {
    private final Map<String,List<String>> rows=new LinkedHashMap<>();
    private final Map<String,String> last=new HashMap<>();
    private final Map<String,Map<String,Integer>> indexes=new HashMap<>();
    private String row="hero";
    private HomeLayout.Geometry geometry=HomeLayout.calculate(1280,720);
    private int top;
    private Crossing crossing;
    private Target railOrigin;

    private static final class Target {
        final String row,item;
        Target(String row,String item){this.row=row;this.item=item;}
    }

    private static final class Crossing {
        final Target source,dest;
        final int direction;
        Crossing(Target source,Target dest,int direction){this.source=source;this.dest=dest;this.direction=direction;}
    }

    public String getRow(){return row;}
    public String getItem(){return last.getOrDefault(row,"");}
    public int getFavoritesTopRow(){return top;}

    boolean setGeometry(HomeLayout.Geometry updated){
        int previous=top;
        geometry=updated;
        normalizeViewport();
        return previous!=top;
    }

    public void sync(Map<String,List<String>> ordered){
        if(rows.equals(ordered))return;
        final Crossing prior=crossing;
        final int selectedSlot=prior!=null&&prior.direction==1
            &&prior.dest.row.equals("favorites")&&current(prior.dest)
            ?index(prior.dest.row,prior.dest.item):-1;
        Map<String,List<String>> previous=new LinkedHashMap<>(rows);
        rows.clear();
        indexes.clear();
        for(Map.Entry<String,List<String>> e:ordered.entrySet())if(!e.getValue().isEmpty()){
            String key=e.getKey();
            List<String> items=new ArrayList<>(e.getValue());
            rows.put(key,items);
            Map<String,Integer> ids=new HashMap<>();
            for(int i=0;i<items.size();i++)ids.put(items.get(i),i);
            indexes.put(key,ids);
            if(!items.contains(last.get(key))){
                List<String> old=previous.get(key);
                int index=old==null?0:old.indexOf(last.get(key));
                last.put(key,items.get(Math.max(0,Math.min(items.size()-1,index))));
            }
        }
        if(!rows.containsKey(row)){row="hero";railOrigin=null;}
        if(prior!=null&&(!contains(prior.source)||!contains(prior.dest))){
            crossing=null;
            // A removal can leave focus on a different tile in the same slot. Keep
            // the immediate reverse only while that slot and its source both exist.
            if(selectedSlot>=0&&row.equals("favorites")&&index(row)==selectedSlot&&contains(prior.source))
                crossing=new Crossing(prior.source,here(),prior.direction);
        }
        normalizeViewport();
    }

    private List<String> items(String row){return rows.getOrDefault(row,Collections.emptyList());}
    private int index(String row){return index(row,last.get(row));}
    private int index(String row,String item){return indexes.getOrDefault(row,Collections.emptyMap()).getOrDefault(item,-1);}
    private boolean contains(Target t){return index(t.row,t.item)>=0;}
    private boolean current(Target t){return row.equals(t.row)&&getItem().equals(t.item);}
    private Target target(String row,int index){
        List<String> items=items(row);
        return items.isEmpty()?null:new Target(row,items.get(Math.max(0,Math.min(index,items.size()-1))));
    }
    private Target remembered(String row){return target(row,index(row));}
    private Target here(){return new Target(row,getItem());}

    private void normalizeViewport(){
        int count=items("favorites").size();
        int rowCount=(count+HomeLayout.FAVORITE_COLS-1)/HomeLayout.FAVORITE_COLS;
        int visible=geometry.visibleFavoriteRows;
        top=Math.max(0,Math.min(top,rowCount-visible));
        int index=index("favorites");
        if(row.equals("favorites")&&index>=0){
            int focused=index/HomeLayout.FAVORITE_COLS;
            if(focused<top)top=focused;
            else if(focused>=top+visible)top=focused-visible+1;
        }
    }

    private void focus(Target t){
        row=t.row;
        last.put(row,t.item);
        normalizeViewport();
    }
    private void move(Target t){
        if(t!=null&&!current(t)){crossing=null;focus(t);}
    }
    public void go(String next){crossing=null;railOrigin=null;Target t=remembered(next);if(t!=null)focus(t);}
    public void restore(String row,String item){restoreExact(row,item);}
    public boolean restoreExact(String row,String item){
        if(row==null||item==null)return false;
        Target t=new Target(row,item);
        if(!contains(t))return false;
        crossing=null;
        focus(t);
        return true;
    }
    public void clearCrossing(){crossing=null;}
    public boolean isRailOpen(){return geometry.sideRail&&row.equals("header")&&railOrigin!=null;}
    void openRail(){
        if(!geometry.sideRail||isRailOpen())return;
        Target first=target("header",0);
        if(first==null)return;
        railOrigin=here();
        crossing=null;
        focus(first);
    }
    boolean closeRail(){
        if(!isRailOpen())return false;
        Target origin=railOrigin;
        railOrigin=null;
        crossing=null;
        Target next=contains(origin)?origin:remembered("hero");
        if(next!=null)focus(next);
        return true;
    }

    public void vertical(int delta){
        if(delta!=1&&delta!=-1)return;
        switch(row){
            case "header":
                if(isRailOpen())move(target("header",index(row)+delta));
                else if(delta>0)move(remembered("hero"));
                return;
            case "hero":
                if(geometry.sideRail&&delta<0)return;
                move(remembered(delta<0?"header":items("app-tools").isEmpty()?"apps":"app-tools"));
                return;
            case "app-tools":move(remembered(delta<0?"hero":"apps"));return;
            case "apps":
                if(delta<0&&index(row)<HomeLayout.APP_COLS){
                    move(remembered(items("app-tools").isEmpty()?"hero":"app-tools"));
                }else move(gridVertical(HomeLayout.APP_COLS,delta));
                return;
            case "favorites":
                if(delta<0&&index(row)<HomeLayout.FAVORITE_COLS){
                    if(!geometry.sideRail)move(remembered("header"));
                }
                else move(gridVertical(HomeLayout.FAVORITE_COLS,delta));
                return;
            default:return;
        }
    }
    private Target gridVertical(int columns,int delta){
        int index=index(row),nextRow=index/columns+delta;
        if(index<0||nextRow<0||nextRow*columns>=items(row).size())return null;
        return target(row,nextRow*columns+index%columns);
    }

    public void horizontal(int delta){
        if(delta!=1&&delta!=-1)return;
        int index=index(row);
        if(index<0)return;
        if(crossing!=null&&crossing.direction==-delta&&current(crossing.dest)&&contains(crossing.source)){
            Target back=crossing.source;
            crossing=null;
            focus(back);
            return;
        }
        switch(row){
            case "header":
                if(isRailOpen()){
                    if(delta>0)closeRail();
                }else move(target(row,index+delta));
                return;
            case "hero":
                if(delta>0)cross(closestFavorite(geometry.heroCenter()),delta);
                else openRail();
                return;
            case "app-tools":
                if(delta<0&&index==0&&geometry.sideRail)openRail();
                else if(delta>0&&index==items(row).size()-1)cross(closestFavorite(geometry.toolsCenter()),delta);
                else move(target(row,index+delta));
                return;
            case "apps":
                int column=index%HomeLayout.APP_COLS;
                if(delta<0&&column==0){openRail();return;}
                if(delta>0&&(column==HomeLayout.APP_COLS-1||index==items(row).size()-1))
                    cross(closestFavorite(geometry.appCenter(index/HomeLayout.APP_COLS)),delta);
                else move(target(row,index+delta));
                return;
            case "favorites":
                int favColumn=index%HomeLayout.FAVORITE_COLS;
                if(delta<0&&favColumn==0){
                    cross(closestLeft(geometry.favoriteCenter(index/HomeLayout.FAVORITE_COLS-top)),delta);
                }else if(favColumn+delta>=0&&favColumn+delta<HomeLayout.FAVORITE_COLS&&index+delta<items(row).size()){
                    move(target(row,index+delta));
                }
                return;
            default:return;
        }
    }
    private void cross(Target t,int delta){
        if(t==null)return;
        crossing=new Crossing(here(),t,delta);
        focus(t);
    }
    private Target closestFavorite(float y){
        int size=items("favorites").size();
        if(size==0)return null;
        int best=top;
        float distance=Float.POSITIVE_INFINITY;
        for(int at=top;at<top+geometry.visibleFavoriteRows&&at*HomeLayout.FAVORITE_COLS<size;at++){
            float d=Math.abs(y-geometry.favoriteCenter(at-top));
            if(d<distance){best=at;distance=d;}
        }
        return target("favorites",best*HomeLayout.FAVORITE_COLS);
    }
    private Target closestLeft(float y){
        Target best=remembered("hero");
        float distance=Math.abs(y-geometry.heroCenter());
        int tools=items("app-tools").size();
        if(tools>0&&Math.abs(y-geometry.toolsCenter())<distance){
            best=target("app-tools",tools-1);
            distance=Math.abs(y-geometry.toolsCenter());
        }
        int size=items("apps").size();
        for(int i=0;i<size;i+=HomeLayout.APP_COLS){
            float d=Math.abs(y-geometry.appCenter(i/HomeLayout.APP_COLS));
            if(d<distance){best=target("apps",Math.min(i+HomeLayout.APP_COLS,size)-1);distance=d;}
        }
        return best;
    }
}
