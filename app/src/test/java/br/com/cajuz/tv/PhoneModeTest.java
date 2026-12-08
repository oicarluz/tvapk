package br.com.cajuz.tv;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PhoneModeTest {
    @Test public void normalTouchscreenUsesPhoneLayout() {
        assertTrue(PhoneMode.isTouchDevice(true, false, false));
    }
    @Test public void televisionWinsOverTouchscreen() {
        assertFalse(PhoneMode.isTouchDevice(true, true, false));
        assertFalse(PhoneMode.isTouchDevice(true, false, true));
        assertFalse(PhoneMode.isTouchDevice(true, true, true));
    }
    @Test public void deviceWithoutTouchRetainsRemoteLayout() {
        assertFalse(PhoneMode.isTouchDevice(false, false, false));
    }
}
