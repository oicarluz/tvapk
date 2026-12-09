package br.com.cajuz.tv;

/** Wrap the two channel sections independently; empty cells are never selectable. */
final class HomeChannelRows {
    static final int COLS=HomeLayout.FAVORITE_COLS;
    final int count, favorites, otherFirstRow, rows;

    HomeChannelRows(int count,int favorites){
        this.count=Math.max(0,count);
        this.favorites=Math.min(this.count,Math.max(0,favorites));
        otherFirstRow=ceil(this.favorites);
        rows=otherFirstRow+ceil(this.count-this.favorites);
    }
    private static int ceil(int n){return (n+COLS-1)/COLS;}
    int rowOf(int index){return index<favorites?index/COLS:otherFirstRow+(index-favorites)/COLS;}
    int start(int row){return row<otherFirstRow?row*COLS:favorites+(row-otherFirstRow)*COLS;}
    int end(int row){return Math.min(start(row)+COLS,row<otherFirstRow?favorites:count);}
    int column(int index){return index-start(rowOf(index));}
    int vertical(int index,int delta){
        int row=rowOf(index)+delta;
        return row<0||row>=rows?-1:Math.min(start(row)+column(index),end(row)-1);
    }
    boolean atRightEdge(int index){
        return index>=0&&index<count&&index==end(rowOf(index))-1;
    }
}
