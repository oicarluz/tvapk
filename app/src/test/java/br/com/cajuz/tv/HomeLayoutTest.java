package br.com.cajuz.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomeLayoutTest {
    @Test public void equalPanelsAndPreviewMaintainsSixteenNine(){
        HomeLayout.Geometry g=HomeLayout.calculate(1280,720);
        assertEquals(64,g.x,.01f);
        assertEquals(36,g.y,.01f);
        assertEquals(g.width,2*g.panelW+HomeLayout.PANEL_GAP,.01f);
        assertEquals(16f/9f,g.heroW/g.heroH,.001f);
        assertEquals(g.panelW,g.heroW,.01f);
    }
    @Test public void threeAppRowsAndFavoriteViewportFitAcrossTvRatios(){
        for(float width:new float[]{720,960,1280,1600,1920,2560}){
            HomeLayout.Geometry g=HomeLayout.calculate(width,720);
            assertTrue(g.total()<=g.height+.01f);
            assertTrue(g.heroW<=g.panelW+.01f);
            assertTrue(g.appH>=38);
            assertTrue(g.visibleFavoriteRows>=5);
            assertEquals(g.panelW,2*HomeLayout.RAIL_PAD+4*g.appW+3*HomeLayout.GRID_GAP,.01f);
            float viewportHeight=HomeLayout.RAIL_TITLE+HomeLayout.RAIL_TITLE_GAP+HomeLayout.RAIL_PAD+
                g.visibleFavoriteRows*g.favoriteH+(g.visibleFavoriteRows-1)*HomeLayout.GRID_GAP+g.favoriteBottomPad;
            assertEquals(g.bodyH,viewportHeight,.01f);
        }
        assertEquals(12,HomeLayout.MAX_PINNED);
    }
    @Test public void clockFitsBelowTwelveAppsAndRightPanelGetsMoreSpace(){
        for(float w:new float[]{960,1280,1920}){
            HomeLayout.Geometry standard=HomeLayout.calculate(w,720);
            HomeLayout.Geometry rail=HomeLayout.calculate(w,720,true);
            assertTrue(rail.total()<=rail.height+.01f);
            assertTrue(rail.bodyH>standard.bodyH);
            assertEquals(16f/9f,rail.heroW/rail.heroH,.001f);
            assertTrue(rail.visibleFavoriteRows>=standard.visibleFavoriteRows);
        }
    }
}
