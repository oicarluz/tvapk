package br.com.cajuz.tv;

/** Measured on the 720-unit TV canvas; geometry is also the D-pad's cross-panel map. */
final class HomeLayout {
    static final float SAFE=.05f, HEADER=40f, HEADER_GAP=8f, BLOCK_GAP=12f,
        RAIL_TITLE=26f, RAIL_TITLE_GAP=4f, RAIL_PAD=6f, CARD_GAP=12f, PANEL_GAP=16f,
        APP_TOOLS=34f, APP_TOP=8f, GRID_GAP=8f, FOOTER=28f;
    static final int APP_COLS=4, APP_ROWS=3, FAVORITE_COLS=3;
    static final int MAX_PINNED=APP_COLS*APP_ROWS;

    static final class Geometry {
        final float x,y,width,height,bodyH,panelW,heroW,heroH,appW,appH,favoriteH,favoriteBottomPad;
        final int visibleFavoriteRows;
        final boolean sideRail;

        Geometry(float w,float h,boolean sideRail){
            this.sideRail=sideRail;
            x=w*SAFE;y=h*SAFE;width=w-2*x;height=h-2*y;
            bodyH=Math.max(1f,height-(sideRail?0:HEADER+HEADER_GAP));
            float leftH=bodyH-(sideRail?FOOTER:0);
            panelW=Math.max(1f,(width-PANEL_GAP)/2f);
            // On unusually wide displays, save enough height for three usable app rows.
            heroH=Math.max(1f,Math.min(panelW*9f/16f,
                leftH-APP_TOP-APP_TOOLS-2*RAIL_PAD-(APP_ROWS-1)*GRID_GAP-APP_ROWS*48f));
            heroW=heroH*16f/9f;
            appW=Math.max(1f,(panelW-2*RAIL_PAD-(APP_COLS-1)*GRID_GAP)/APP_COLS);
            float appRoom=leftH-heroH-APP_TOP-APP_TOOLS-2*RAIL_PAD-(APP_ROWS-1)*GRID_GAP;
            appH=Math.max(1f,Math.min(appW*9f/16f,appRoom/APP_ROWS));
            favoriteH=Math.max(48f,Math.min(78f,((panelW-2*RAIL_PAD-(FAVORITE_COLS-1)*GRID_GAP)/FAVORITE_COLS)*.46f));
            float gridH=bodyH-RAIL_TITLE-RAIL_TITLE_GAP-2*RAIL_PAD;
            visibleFavoriteRows=Math.max(1,(int)((gridH+GRID_GAP)/(favoriteH+GRID_GAP)));
            favoriteBottomPad=RAIL_PAD+Math.max(0f,gridH-(visibleFavoriteRows*favoriteH+(visibleFavoriteRows-1)*GRID_GAP));
        }

        float appCenter(int row){return heroH+APP_TOP+APP_TOOLS+RAIL_PAD+row*(appH+GRID_GAP)+appH/2f;}
        float favoriteCenter(int viewportRow){return RAIL_TITLE+RAIL_TITLE_GAP+RAIL_PAD+viewportRow*(favoriteH+GRID_GAP)+favoriteH/2f;}
        float toolsCenter(){return heroH+APP_TOP+APP_TOOLS/2f;}
        float heroCenter(){return heroH/2f;}
        float total(){return (sideRail?FOOTER:HEADER+HEADER_GAP)+heroH+APP_TOP+APP_TOOLS+2*RAIL_PAD+(APP_ROWS-1)*GRID_GAP+APP_ROWS*appH;}
    }
    static Geometry calculate(float width,float height){return calculate(width,height,false);}
    static Geometry calculate(float width,float height,boolean sideRail){return new Geometry(width,height,sideRail);}
}
