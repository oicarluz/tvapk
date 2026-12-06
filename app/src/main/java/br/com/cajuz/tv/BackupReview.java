package br.com.cajuz.tv;

/** Holds one inspected candidate in memory. Only the confirmation step can consume it. */
final class BackupReview<T> {
    enum Page { ACTIONS, REVIEW, CONFIRM }
    enum Focus { CHECK, EXPORT, CLOSE, RESTORE, KEEP, REPLACE }
    enum Scope {
        LAUNCHER("Somente launcher", "Aplica preferências compatíveis do launcher. As listas IPTV atuais são preservadas."),
        IPTV("Somente IPTV", "Substitui listas, canais, favoritos, regras e preferências IPTV. O launcher é preservado."),
        BOTH("IPTV e launcher", "Substitui listas, canais, favoritos, regras e preferências IPTV e aplica as preferências compatíveis do launcher.");
        final String label, effect;
        Scope(String label, String effect) { this.label=label; this.effect=effect; }
        static Scope from(boolean nativeOnly,boolean includesNative) {
            return nativeOnly ? LAUNCHER : includesNative ? BOTH : IPTV;
        }
    }

    private Page page=Page.ACTIONS;
    private Focus focus=Focus.CHECK;
    private T candidate;
    Page page(){return page;}
    Focus focus(){return focus;}
    T inspected(){return candidate;}
    void picker(boolean export){focus=export?Focus.EXPORT:Focus.CHECK;}
    void inspected(T value){
        if(page!=Page.ACTIONS||value==null)return;
        candidate=value;page=Page.REVIEW;focus=Focus.CLOSE;
    }
    void requestRestore(){
        if(page==Page.REVIEW&&candidate!=null){page=Page.CONFIRM;focus=Focus.KEEP;}
    }
    boolean back(){
        if(page==Page.CONFIRM){page=Page.REVIEW;focus=Focus.RESTORE;return true;}
        if(page==Page.REVIEW){candidate=null;page=Page.ACTIONS;focus=Focus.CHECK;return true;}
        return false;
    }
    T confirm(){
        if(page!=Page.CONFIRM||candidate==null)return null;
        T value=candidate;candidate=null;page=Page.ACTIONS;focus=Focus.CHECK;return value;
    }
}
