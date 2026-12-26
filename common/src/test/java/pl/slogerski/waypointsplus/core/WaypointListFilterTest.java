package pl.slogerski.waypointsplus.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaypointListFilterTest {
    private final Waypoint oldest = point("Home", "minecraft:overworld");
    private final Waypoint middle = point("Nether Home", "minecraft:the_nether");
    private final Waypoint newest = point("Home mine", "minecraft:overworld");
    private final List<Waypoint> waypoints = List.of(oldest, middle, newest);

    @Test void showsNewestFirstWithoutChangingSource() {
        assertEquals(List.of(newest, middle, oldest), WaypointListFilter.filter(waypoints, "", ""));
        assertEquals(List.of(oldest, middle, newest), waypoints);
        assertEquals(List.of(newest, middle, oldest), WaypointListFilter.filter(waypoints, "", "  "));
    }

    @Test void combinesNameAndDimensionFilters() {
        assertEquals(List.of(newest, oldest), WaypointListFilter.filter(waypoints, "minecraft:overworld", " hOmE "));
        assertEquals(List.of(middle), WaypointListFilter.filter(waypoints, "minecraft:the_nether", "HOME"));
        assertEquals(List.of(newest), WaypointListFilter.filter(waypoints, "", "mine"));
        assertTrue(WaypointListFilter.filter(waypoints, "minecraft:the_nether", "mine").isEmpty());
        assertTrue(WaypointListFilter.filter(List.of(), "", "Home").isEmpty());
    }

    @Test void editingDoesNotMoveAnOldWaypointToTheTop() {
        var edited = new ArrayList<>(waypoints);
        Waypoint renamed = point("Renamed", oldest.dimension());
        edited.set(0, renamed);
        assertEquals(List.of(newest, middle, renamed), WaypointListFilter.filter(edited, "", ""));
    }

    @Test void matchesIndependentlyOfSystemLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            Waypoint point = point("MINE ŁĄKA", "minecraft:overworld");
            assertEquals(List.of(point), WaypointListFilter.filter(List.of(point), "", "mine łąka"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static Waypoint point(String name, String dimension) {
        return new Waypoint(UUID.randomUUID(), name, "test", dimension, 0, 64, 0, "FFFFFFFF");
    }
}
