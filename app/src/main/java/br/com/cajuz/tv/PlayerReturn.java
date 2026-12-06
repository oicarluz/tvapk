package br.com.cajuz.tv;

import java.util.List;
import java.util.function.Function;

/** Return to a logical target, never silently attach a missing target to another channel. */
final class PlayerReturn {
    enum Surface { HOME, SEARCH, LIBRARY }

    final Surface surface;
    final String row, item, channelKey;
    final int header;

    private PlayerReturn(Surface surface,String row,String item,String channelKey,int header){
        this.surface=surface;this.row=row;this.item=item;this.channelKey=channelKey;this.header=header;
    }
    static PlayerReturn home(String row,String item){return new PlayerReturn(Surface.HOME,row,item,null,0);}
    static PlayerReturn overlay(boolean library,String channelKey,int header){
        return new PlayerReturn(library?Surface.LIBRARY:Surface.SEARCH,null,null,channelKey,header);
    }
    boolean sameOverlay(boolean library){return surface==(library?Surface.LIBRARY:Surface.SEARCH);}
    boolean restoreHome(HomeNavigation nav){return surface==Surface.HOME&&nav.restoreExact(row,item);}
    static <T> int exactIndex(String key,List<T> rows,Function<T,String> identity){
        if(key!=null)for(int i=0;i<rows.size();i++)if(key.equals(identity.apply(rows.get(i))))return i;
        return -1;
    }
}
