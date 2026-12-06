package br.com.cajuz.tv;

/** Pure D-pad grid policy shared by channel search and browsing. */
final class ChannelGridNavigation {
    static final int COLUMNS=4;
    static final int UP=0, DOWN=1, LEFT=2, RIGHT=3;
    private ChannelGridNavigation(){}
    static int step(int selected,int count,int direction){
        if(selected<0||selected>=count)return -1;
        int column=selected%COLUMNS;
        switch(direction){
            case UP: return selected<COLUMNS?-1:selected-COLUMNS;
            case DOWN:
                int nextRow=selected-column+COLUMNS;
                return nextRow<count?Math.min(selected+COLUMNS,count-1):selected;
            case LEFT: return column>0?selected-1:selected;
            case RIGHT: return column<COLUMNS-1&&selected+1<count?selected+1:selected;
            default: return selected;
        }
    }
    static int restore(int oldPosition,int keyPosition,int count){
        if(count<=0||oldPosition<0)return -1;
        if(keyPosition>=0&&keyPosition<count)return keyPosition;
        return Math.min(oldPosition,count-1);
    }
}
