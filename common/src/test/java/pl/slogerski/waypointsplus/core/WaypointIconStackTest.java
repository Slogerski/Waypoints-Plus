package pl.slogerski.waypointsplus.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaypointIconStackTest {
    @Test
    void retainsOnlyTheFourNearestIcons() {
        WaypointIconStack<Icon> stack = new WaypointIconStack<>(Icon::distanceSquared);
        Icon nearest = new Icon("sword", 4);
        Icon second = new Icon("heart", 9);
        Icon third = new Icon("diamond", 16);
        Icon fourth = new Icon("pickaxe", 25);
        for (Icon icon : List.of(fourth, new Icon("flag", 81), third, second, new Icon("chest", 36), nearest)) {
            stack.add(icon);
        }
        assertEquals(4, stack.size());
        assertEquals(List.of(nearest, second, third, fourth), List.of(stack.get(0), stack.get(1), stack.get(2), stack.get(3)));
    }

    @Test
    void tiesKeepTheirOrderAndClearingReusesTheStack() {
        WaypointIconStack<Icon> stack = new WaypointIconStack<>(Icon::distanceSquared);
        Icon first = new Icon("first", 16);
        Icon second = new Icon("second", 16);
        stack.add(first);
        stack.add(second);
        assertEquals(first, stack.get(0));
        assertEquals(second, stack.get(1));
        stack.clear();
        assertEquals(0, stack.size());
        stack.add(second);
        assertEquals(1, stack.size());
        assertEquals(second, stack.get(0));
    }

    @Test
    void iconsAreDrawnAfterTextFromFarthestToNearest() {
        assertTrue(WaypointIconStack.PANEL_ORDER < WaypointIconStack.TEXT_ORDER);
        int previous = WaypointIconStack.TEXT_ORDER;
        for (int rank = 3; rank >= 0; rank--) {
            int order = WaypointIconStack.drawOrder(rank);
            assertTrue(previous < order);
            previous = order;
        }
        assertEquals(0f, WaypointIconStack.offset(0, 1.2f));
        assertEquals(7.5f, WaypointIconStack.offset(3, 0.5f));
    }

    private record Icon(String name, double distanceSquared) { }
}
