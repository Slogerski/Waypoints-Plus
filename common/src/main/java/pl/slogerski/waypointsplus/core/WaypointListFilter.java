package pl.slogerski.waypointsplus.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WaypointListFilter {
    private WaypointListFilter() { }

    public static List<Waypoint> filter(List<Waypoint> waypoints, String dimension, String query) {
        String term = query.strip().toLowerCase(Locale.ROOT);
        List<Waypoint> result = new ArrayList<>();
        var iterator = waypoints.listIterator(waypoints.size());
        while (iterator.hasPrevious()) {
            Waypoint waypoint = iterator.previous();
            if (WaypointDimensionFilter.matches(dimension, waypoint.dimension())
                    && (term.isEmpty() || waypoint.name().toLowerCase(Locale.ROOT).contains(term))) {
                result.add(waypoint);
            }
        }
        return List.copyOf(result);
    }
}
