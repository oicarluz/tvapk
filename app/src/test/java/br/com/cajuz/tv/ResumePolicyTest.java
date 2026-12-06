package br.com.cajuz.tv;

import org.junit.Test;
import static org.junit.Assert.*;
import static br.com.cajuz.tv.ResumePolicy.*;

public class ResumePolicyTest {
    @Test public void transientLaunchAcceptsFreshColdOrWarmRequests(){
        assertTrue(ResumePolicy.acceptsTransientLaunch(false,false));
    }

    @Test public void transientLaunchCannotReplayOnRestore(){
        assertFalse(ResumePolicy.acceptsTransientLaunch(true,false));
        assertFalse(ResumePolicy.acceptsTransientLaunch(false,true));
        assertFalse(ResumePolicy.acceptsTransientLaunch(true,true));
    }

    @Test public void noPreferenceAndIdleNeverAutoplay(){
        assertEquals(Mode.CONFIRM,mode(null));
        assertEquals(Mode.CONFIRM,mode("idle"));
        assertEquals(Mode.CONFIRM,mode("unknown"));
        assertFalse(auto(mode(null),Action.RESUME));
        assertFalse(auto(mode("idle"),Action.RESUME));
    }
    @Test public void explicitLegacyModesOnlyStartAValidLastChannel(){
        assertEquals(Mode.PREVIEW,mode("preview"));
        assertEquals(Mode.FULLSCREEN,mode("fullscreen"));
        assertTrue(auto(mode("preview"),Action.RESUME));
        assertTrue(auto(mode("fullscreen"),Action.RESUME));
        for(Action unavailable:new Action[]{Action.CONFIGURE,Action.CHOOSE,Action.MISSING,Action.LOADING}){
            assertFalse(auto(mode("preview"),unavailable));
            assertFalse(auto(mode("fullscreen"),unavailable));
        }
    }
    @Test public void explicitOverlayReturnOutranksFullscreenAutoplay(){
        assertTrue(autoFullscreen(Mode.FULLSCREEN,Action.RESUME,false));
        assertFalse(autoFullscreen(Mode.FULLSCREEN,Action.RESUME,true));
        assertTrue(auto(Mode.FULLSCREEN,Action.RESUME));
        assertFalse(autoFullscreen(Mode.FULLSCREEN,Action.MISSING,false));
        assertFalse(autoFullscreen(Mode.PREVIEW,Action.RESUME,false));
        assertFalse(autoFullscreen(Mode.CONFIRM,Action.RESUME,false));
    }
    @Test public void emptyAndUnknownHistoryHaveDifferentActions(){
        assertEquals(Action.LOADING,action(false,false,false,false,false));
        assertEquals(Action.CONFIGURE,action(true,false,false,false,false));
        assertEquals(Action.CHOOSE,action(true,true,false,false,false));
    }
    @Test public void horizontalDpadNeedsACurrentChannelBeforeUsingZap(){
        assertFalse(canZapFromHero(false));
        assertTrue(canZapFromHero(true));
    }

    @Test public void removedChannelCannotAutoselectAnother(){
        assertEquals(Action.RESUME,action(true,true,true,true,false));
        assertEquals(Action.MISSING,action(true,true,true,false,false));
        assertEquals(Action.MISSING,action(true,true,true,true,true));
        assertEquals(Action.CONFIGURE,action(true,false,true,false,true));
    }
}
