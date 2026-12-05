package br.com.cajuz.tv;
import java.util.*;
/** Pure logic for digital channel selection and debounce cancellation. */
final class RemoteNavigationPolicy {
    static final long FOCUS_DELAY_MS=400L, NUMBER_DELAY_MS=1200L, LONG_OK_MS=500L;
    private long revision=0;
    private String pending="";
    long focus(String channel){pending=channel==null?"":channel;return ++revision;}
    void cancel(){pending="";revision++;}
    boolean accept(long token,String channel){return token==revision&&!pending.isEmpty()&&pending.equals(channel);}
    static String appendDigit(String current,int digit){if(digit<0||digit>9)return current;if(current.length()>=6)return Integer.toString(digit);return current+digit;}
    static int adjacent(List<Integer> ordered,int current,int delta){
        if(ordered.isEmpty())return 0;
        int i=ordered.indexOf(current);
        if(i>=0)return ordered.get(Math.floorMod(i+(delta>0?1:-1),ordered.size()));
        if(delta>0){for(int n:ordered)if(n>current)return n;return ordered.get(0);}
        for(int j=ordered.size()-1;j>=0;j--)if(ordered.get(j)<current)return ordered.get(j);
        return ordered.get(ordered.size()-1);
    }
}