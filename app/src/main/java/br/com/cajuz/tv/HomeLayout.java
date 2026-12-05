package br.com.cajuz.tv;

/** Shared deterministic 720-unit geometry. All content and focus expansion fit inside the safe area. */
final class HomeLayout {
    static final float SAFE=.05f, HEADER=40f, HEADER_GAP=8f, BLOCK_GAP=12f,
        RAIL_TITLE=30f, RAIL_TITLE_GAP=5f, RAIL_PAD=6f, CARD_GAP=12f, PANEL_GAP=16f;
    static final int CARD_COUNT=8;
    static final class Geometry {
        final float x,y,width,height,cardW,cardH,railH,heroW,heroH;
        Geometry(float w,float h){
            x=w*SAFE;y=h*SAFE;width=w-2*x;height=h-2*y;
            float remaining=Math.max(0,height-HEADER-HEADER_GAP-2*BLOCK_GAP-2*(RAIL_TITLE+RAIL_TITLE_GAP+2*RAIL_PAD));
            cardW=Math.max(1,Math.min((width-2*RAIL_PAD-(CARD_COUNT-1)*CARD_GAP)/CARD_COUNT,remaining*.23f*16f/9f));
            cardH=cardW*9f/16f;railH=RAIL_TITLE+RAIL_TITLE_GAP+2*RAIL_PAD+cardH;
            float available=Math.max(1,height-HEADER-HEADER_GAP-2*BLOCK_GAP-2*railH);
            heroH=Math.min(available,width*.58f*9f/16f);heroW=heroH*16f/9f;
        }
        float total(){return HEADER+HEADER_GAP+heroH+2*BLOCK_GAP+2*railH;}
    }
    static Geometry calculate(float width,float height){return new Geometry(width,height);}
}