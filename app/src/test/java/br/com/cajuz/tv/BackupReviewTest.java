package br.com.cajuz.tv;

import org.junit.Test;
import static org.junit.Assert.*;
import static br.com.cajuz.tv.BackupReview.*;

public class BackupReviewTest {
    @Test public void openingAndPickerCancelDoNotAuthorizeRestoration(){
        BackupReview<Object> review=new BackupReview<>();
        assertEquals(Focus.CHECK,review.focus());
        review.picker(true);
        assertEquals(Focus.EXPORT,review.focus());
        assertNull(review.confirm());
        review.picker(false);
        assertEquals(Focus.CHECK,review.focus());
        review.inspected(null);
        review.requestRestore();
        assertNull(review.confirm());
        assertEquals(Page.ACTIONS,review.page());
    }

    @Test public void inspectingAndKeepingCurrentDataNeverConsumesCandidate(){
        BackupReview<String> review=new BackupReview<>();
        review.inspected("synthetic candidate");
        assertEquals(Page.REVIEW,review.page());
        assertEquals(Focus.CLOSE,review.focus());
        assertNull(review.confirm());
        review.requestRestore();
        assertEquals(Focus.KEEP,review.focus());
        assertTrue(review.back());
        assertEquals(Focus.RESTORE,review.focus());
        assertNull(review.confirm());
        assertTrue(review.back());
        assertEquals(Focus.CHECK,review.focus());
        assertNull(review.inspected());
        assertFalse(review.back());
    }

    @Test public void onlyExplicitConfirmationConsumesTheInspectedObjectOnce(){
        BackupReview<Object> review=new BackupReview<>();
        Object checked=new Object();
        review.inspected(checked);
        review.requestRestore();
        review.inspected(new Object());
        assertSame(checked,review.confirm());
        assertNull(review.confirm());
        assertNull(review.inspected());
        assertEquals(Page.ACTIONS,review.page());
    }

    @Test public void scopeDoesNotTreatNativeOnlyAsZeroIptvChannels(){
        assertEquals(Scope.LAUNCHER,Scope.from(true,true));
        assertEquals(Scope.IPTV,Scope.from(false,false));
        assertEquals(Scope.BOTH,Scope.from(false,true));
        assertTrue(Scope.LAUNCHER.effect.contains("preservadas"));
        assertTrue(Scope.IPTV.effect.contains("launcher é preservado"));
    }
}
