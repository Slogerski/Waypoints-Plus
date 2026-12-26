package pl.slogerski.waypointsplus.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdvancedSettingsLayoutTest {
    @Test void centersResponsiveWidthAndAnchorsFooter() {
        for (int width : new int[] {320, 406, 480, 640, 1920, 3840}) {
            for (int height : new int[] {180, 240, 278, 540, 1080}) {
                var layout = AdvancedSettingsLayout.of(width, height);
                assertTrue(Math.abs(layout.left() - (width - layout.right())) <= 1);
                assertEquals(Math.max(280, Math.round(width * 0.6f)), layout.right() - layout.left());
                assertEquals(height - 8, layout.footerY() + 20);
                int resetStart = width / 2 - layout.resetWidth() / 2;
                assertTrue(layout.left() + 10 + layout.sideButtonWidth() < resetStart);
                assertTrue(resetStart + layout.resetWidth() < layout.right() - 10 - layout.sideButtonWidth());
            }
        }
    }

    @Test void usesMinecraftFormattingColors() {
        assertEquals(0xFF55FF55, AdvancedSettingsLayout.toggleColor(true));
        assertEquals(0xFFFF5555, AdvancedSettingsLayout.toggleColor(false));
        assertEquals(0xB3000000, AdvancedSettingsLayout.SEPARATOR_COLOR);
    }
}
