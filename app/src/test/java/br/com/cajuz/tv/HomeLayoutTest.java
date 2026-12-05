package br.com.cajuz.tv;
import org.junit.Test;
import static org.junit.Assert.*;
public class HomeLayoutTest {
 @Test public void standardTvLayoutFits(){HomeLayout.Geometry g=HomeLayout.calculate(1280,720);assertEquals(64,g.x,.01f);assertEquals(36,g.y,.01f);assertTrue(g.total()<=g.height+.01f);assertEquals(16f/9f,g.heroW/g.heroH,.001f);assertEquals(16f/9f,g.cardW/g.cardH,.001f);assertTrue(g.heroH>=315);assertTrue(g.width-g.heroW-HomeLayout.PANEL_GAP>400);}
 @Test public void layoutFitsWideAndFourByThree(){for(float w:new float[]{960,1280,1600}){HomeLayout.Geometry g=HomeLayout.calculate(w,720);assertTrue(g.total()<=g.height+.01f);assertTrue(g.width-g.heroW-HomeLayout.PANEL_GAP>0);assertTrue((g.cardW*.06f)/2<=HomeLayout.RAIL_PAD+.01f);}}
}