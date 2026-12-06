package br.com.cajuz.tv;

/** Only explicit preference values can start playback without the launcher OK. */
final class ResumePolicy {
    enum Mode { CONFIRM, PREVIEW, FULLSCREEN }
    enum Action { LOADING, CONFIGURE, CHOOSE, MISSING, RESUME }

    private ResumePolicy(){}

    static Mode mode(String stored){
        if("preview".equals(stored))return Mode.PREVIEW;
        if("fullscreen".equals(stored))return Mode.FULLSCREEN;
        return Mode.CONFIRM;
    }

    static Action action(boolean loaded,boolean hasVisible,boolean hasHistory,boolean available,boolean waitForChoice){
        if(!loaded)return Action.LOADING;
        if(!hasVisible)return Action.CONFIGURE;
        if(waitForChoice||hasHistory&&!available)return Action.MISSING;
        return hasHistory&&available?Action.RESUME:Action.CHOOSE;
    }

    /** One-shot play/search requests must not be replayed by a restored activity. */
    static boolean acceptsTransientLaunch(boolean recreating, boolean fromHistory){
        return !recreating && !fromHistory;
    }

    /** Horizontal D-pad is navigation, not a first-channel shortcut. */
    static boolean canZapFromHero(boolean hasCurrentChannel){return hasCurrentChannel;}

    /** An explicit overlay return outranks automatic fullscreen, but not preview restoration. */
    static boolean autoFullscreen(Mode mode,Action action,boolean overlayOpen){
        return !overlayOpen&&mode==Mode.FULLSCREEN&&auto(mode,action);
    }

    static boolean auto(Mode mode,Action action){
        return action==Action.RESUME&&(mode==Mode.PREVIEW||mode==Mode.FULLSCREEN);
    }
}
