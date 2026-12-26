package pl.slogerski.waypointsplus.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WaypointListLayoutTest {
    @Test void anchorsFooterToScreenBottomForEveryListSize() {
        var list = new WaypointListLayout();
        for (int height : new int[] {240, 270, 540, 1080}) {
            for (int count : new int[] {0, 1, 6, 1000}) {
                list.configure(height, count);
                assertEquals(height - 8, list.footerY() + 20);
                assertEquals(count > list.rowCount(), list.scrollable());
                assertTrue(list.bottom() + 11 <= list.footerY());
            }
        }
    }

    @Test void fitsWholeRowsAboveTheFixedFooter() {
        var list = new WaypointListLayout();
        for (int height = 132; height < 1200; height++) {
            list.configure(height, 1000);
            assertEquals(height - 8, list.footerY() + 20);
            assertTrue(list.bottom() + 11 <= list.footerY());
            assertTrue(list.bottom() + 11 + WaypointListLayout.ROW_HEIGHT > list.footerY());
        }
        list.configure(281, 7);
        assertEquals(6, list.rowCount());
        assertTrue(list.scrollable());
        list.configure(282, 7);
        assertEquals(7, list.rowCount());
        assertEquals(274, list.footerY() + 20);
        assertFalse(list.scrollable());
        list.configure(1080, 8);
        assertEquals(38, list.rowCount());
        assertFalse(list.scrollable());
    }

    @Test void keepsFooterInPlaceWhileFiltering() {
        var list = new WaypointListLayout();
        list.configure(540, 100);
        int footer = list.footerY();
        int rows = list.rowCount();
        list.scrollTo(list.maxScroll());
        for (int count : new int[] {30, 1, 0, rows, rows + 1, 100}) {
            list.configure(540, count);
            assertEquals(footer, list.footerY());
            assertEquals(rows, list.rowCount());
            assertEquals(Math.min(count, rows + 1), list.slotCount());
            assertEquals(count > rows, list.scrollable());
            assertTrue(list.offset() <= list.maxScroll());
        }
        list.configure(300, 1);
        assertTrue(list.footerY() < footer);
        int resizedFooter = list.footerY();
        list.configure(300, 100);
        assertEquals(resizedFooter, list.footerY());
    }

    @Test void clipsAndClampsScrolling() {
        var list = new WaypointListLayout();
        list.configure(270, 1000);
        assertEquals(7, list.slotCount());
        list.scrollTo(12.5);
        assertEquals(0, list.firstIndex());
        assertTrue(list.visible(0));
        assertTrue(list.visible(6));
        assertFalse(list.visible(7));
        list.scrollTo(25);
        assertEquals(1, list.firstIndex());
        assertFalse(list.visible(0));
        assertEquals(WaypointListLayout.TOP, list.rowY(1));
        list.scrollTo(Double.MAX_VALUE);
        assertEquals(list.bottom(), list.rowY(999) + 20);
        assertEquals(list.bottom(), list.thumbTop() + list.thumbHeight());
        list.configure(270, 2);
        assertEquals(0, list.offset());
        assertFalse(list.visible(2));
        list.scrollTo(Double.NaN);
        assertEquals(0, list.offset());
    }

    @Test void dragsOnlyActiveScrollbarAndKeepsEqualGaps() {
        var list = new WaypointListLayout();
        list.configure(270, 100);
        int left = 60;
        int barX = list.scrollbarX(left);
        assertEquals(barX - (left + 342 + 20), list.confirmationX(left) - barX - WaypointListLayout.SCROLLBAR_WIDTH);
        assertFalse(list.pressScrollbar(barX - 1, 80, left));
        assertFalse(list.pressScrollbar(barX, list.footerY(), left));
        assertFalse(list.pressScrollbar(barX, WaypointListLayout.TOP - 1, left));
        assertTrue(list.pressScrollbar(barX, list.thumbTop() + 2, left));
        assertTrue(list.dragScrollbar(10000));
        assertEquals(list.maxScroll(), list.offset());
        assertTrue(list.releaseScrollbar());
        assertFalse(list.dragScrollbar(0));
        assertTrue(list.pressScrollbar(barX, WaypointListLayout.TOP, left));
        assertEquals(0, list.offset());
        list.configure(270, 2);
        assertFalse(list.releaseScrollbar());
    }

    @Test void handlesWindowsTooShortForWaypointRows() {
        var list = new WaypointListLayout();
        list.configure(100, 50);
        assertEquals(72, list.footerY());
        assertEquals(0, list.slotCount());
        assertEquals(WaypointListLayout.TOP, list.bottom());
        assertFalse(list.scrollable());
        assertEquals(0, list.thumbHeight());
        assertFalse(list.pressScrollbar(366, 80, 0));
    }
}
