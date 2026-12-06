package br.com.cajuz.tv;

import java.util.List;

/** Restores an item by channel identity; if filtered out, selects its nearest surviving neighbor. */
final class VisibilityFocus {
    private VisibilityFocus(){}
    static int restore(List<String> newKeys,String selected,int formerIndex){
        if(newKeys.isEmpty())return -1;
        if(selected!=null){int i=newKeys.indexOf(selected);if(i>=0)return i;}
        return Math.max(0,Math.min(formerIndex,newKeys.size()-1));
    }
}
