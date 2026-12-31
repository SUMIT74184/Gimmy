package com.gimmy.player.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class AppearanceTest {
    @Test public void savedAccentKeepsItsHueAndStrength() {
        for (int hue = 0; hue < Appearance.HUES; hue++) for (boolean soft : new boolean[]{false, true}) {
            int accent = Appearance.accent(hue, soft);
            assertEquals(hue, Appearance.hue(accent));
            assertEquals(soft, Appearance.soft(accent));
        }
        assertEquals(-1, Appearance.hue(0));
        assertEquals(-1, Appearance.hue(1));
        assertFalse(Appearance.soft(1));
        assertEquals(-1, Appearance.hue(Appearance.GREY));
        assertFalse(Appearance.soft(Appearance.GREY));
    }
}
