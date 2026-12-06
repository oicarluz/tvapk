package br.com.cajuz.tv;

/** Focus keys are source identities or named actions, never visual indices. */
final class IptvListNavigation {
    static final String ADD="action:add", SHARED="action:guide", TOGGLE="action:toggle";
    enum Page { LIST, SOURCE, ADD, GUIDE, CONFIRM_DISABLE, CONFIRM_REMOVE }
    Page page=Page.LIST;
    String sourceId, focus;
    static String sourceKey(String id){return "source:"+id;}
    void open(String id){sourceId=id;page=Page.SOURCE;focus=TOGGLE;}
    void add(){page=Page.ADD;focus="action:link";}
    void guide(){page=Page.GUIDE;focus="action:shared-url";}
    void confirm(boolean removal){page=removal?Page.CONFIRM_REMOVE:Page.CONFIRM_DISABLE;focus="action:cancel";}
    static boolean lastActive(boolean enabled,int count){return enabled&&count==1;}
    void imported(String id){if(page==Page.ADD){page=Page.LIST;focus=sourceKey(id);}}
    void removed(String neighborId){page=Page.LIST;sourceId=null;focus=neighborId==null?ADD:sourceKey(neighborId);}
    boolean back(){
        switch(page){
            case SOURCE: page=Page.LIST;focus=sourceKey(sourceId);sourceId=null;return true;
            case ADD: page=Page.LIST;focus=ADD;return true;
            case GUIDE: page=Page.LIST;focus=SHARED;return true;
            case CONFIRM_DISABLE: page=Page.SOURCE;focus=TOGGLE;return true;
            case CONFIRM_REMOVE: page=Page.SOURCE;focus="action:remove";return true;
            default: return false;
        }
    }
}
