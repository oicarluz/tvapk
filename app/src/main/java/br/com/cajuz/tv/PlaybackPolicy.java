package br.com.cajuz.tv;

import java.util.List;
import java.util.function.Function;

/** Pure, regression-testable startup and recovery policy. */
final class PlaybackPolicy {
    static final int MAX_SOURCE_ATTEMPTS=4;
    static final long BUFFER_TIMEOUT_MS=25000L;
    static final long RECONNECT_DELAY_MS=1500L;
    enum State { LIBRARY_LOADING, EMPTY, CONNECTING, BUFFERING, READY, OFFLINE, FAILED }
    static <T> T startup(List<T> visible,List<T> favorites,String last,Function<T,String> key){
        if(visible.isEmpty())return null;
        if(last!=null&&!last.isEmpty())for(T c:visible)if(last.equals(key.apply(c)))return c;
        for(T fav:favorites)for(T c:visible)if(key.apply(fav).equals(key.apply(c)))return c;
        return visible.get(0);
    }
    static boolean nextSource(boolean allowed,int index,int total){
        return allowed&&index+1<Math.min(total,MAX_SOURCE_ATTEMPTS);
    }
    static boolean reconnect(boolean online,State state,boolean pending){
        return online&&state==State.OFFLINE&&!pending;
    }
}