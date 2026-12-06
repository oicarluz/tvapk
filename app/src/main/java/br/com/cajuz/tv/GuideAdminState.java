package br.com.cajuz.tv;

/** Presentation-only guide status. The last refresh is not a guarantee of current listings. */
final class GuideAdminState {
    enum Cache { NONE, FRESH, UPDATE_DUE }
    private GuideAdminState(){}
    static Cache cache(long stamp,long now,long interval){
        if(stamp<=0)return Cache.NONE;
        return now>=stamp&&now-stamp>=Math.max(1,interval)?Cache.UPDATE_DUE:Cache.FRESH;
    }
    static String intervalHours(long interval){
        return Long.toString(Math.max(1,Math.min(24,interval/3600000L)));
    }
}
