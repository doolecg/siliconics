package dev.siliconics.core.radio;

import static dev.siliconics.core.radio.CardTier.ADVANCED;
import static dev.siliconics.core.radio.CardTier.BASIC;
import static dev.siliconics.core.radio.Weather.CLEAR;
import static dev.siliconics.core.radio.Weather.RAIN;
import static dev.siliconics.core.radio.Weather.THUNDER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RadioTest {
    @Test void clearSkyGivesFullSpeed() {
        assertEquals(1_000, Radio.mbps(BASIC, 100, CLEAR, CLEAR));
        assertEquals(10_000, Radio.mbps(ADVANCED, 100, CLEAR, CLEAR));
    }
    @Test void rainHalves() {
        assertEquals(500, Radio.mbps(BASIC, 100, RAIN, CLEAR));
        assertEquals(500, Radio.mbps(BASIC, 100, CLEAR, RAIN));
        assertEquals(500, Radio.mbps(BASIC, 100, RAIN, RAIN));
    }
    @Test void thunderCutsToTenth() {
        assertEquals(100, Radio.mbps(BASIC, 100, RAIN, THUNDER));
        assertEquals(1_000, Radio.mbps(ADVANCED, 100, THUNDER, CLEAR));
    }
    @Test void dryBiomeIgnoresRain() {
        assertEquals(CLEAR, Weather.at(true, false, true));
        assertEquals(CLEAR, Weather.at(true, true, true));
        assertEquals(RAIN, Weather.at(true, false, false));
        assertEquals(THUNDER, Weather.at(true, true, false));
        assertEquals(CLEAR, Weather.at(false, false, false));
    }
    @Test void outOfRangeIsZero() {
        assertEquals(1_000, Radio.mbps(BASIC, 2_000, CLEAR, CLEAR));
        assertEquals(0, Radio.mbps(BASIC, 2_000.01, CLEAR, CLEAR));
        assertEquals(10_000, Radio.mbps(ADVANCED, 10_000, CLEAR, CLEAR));
        assertEquals(0, Radio.mbps(ADVANCED, 10_000.01, CLEAR, CLEAR));
    }
    @Test void fifthRelayMayNotLoad() {
        assertTrue(Radio.mayLoadRelay(3, RadioSettings.DEFAULT));
        assertFalse(Radio.mayLoadRelay(4, RadioSettings.DEFAULT));
    }
}
