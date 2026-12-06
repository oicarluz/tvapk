package br.com.cajuz.tv;
import org.junit.Test;
import static org.junit.Assert.*;

public class GuideAdminStateTest {
    @Test public void distinguishesNoDownloadFromARecentOne(){
        assertEquals(GuideAdminState.Cache.NONE,GuideAdminState.cache(0,10000,1000));
        assertEquals(GuideAdminState.Cache.FRESH,GuideAdminState.cache(9001,10000,1000));
    }
    @Test public void agedCacheIsNotTreatedAsMissing(){
        assertEquals(GuideAdminState.Cache.UPDATE_DUE,GuideAdminState.cache(9000,10000,1000));
    }
    @Test public void aClockSetBackDoesNotImmediatelyAgeCache(){
        assertEquals(GuideAdminState.Cache.FRESH,GuideAdminState.cache(20000,10000,1000));
    }
    @Test public void intervalReflectsPreferences(){
        assertEquals("6",GuideAdminState.intervalHours(21600000L));
        assertEquals("24",GuideAdminState.intervalHours(86400000L));
    }
}
