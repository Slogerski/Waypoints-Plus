package pl.slogerski.waypointsplus.fabric;

final class WaypointCountText {
    private WaypointCountText() { }

    static String format(int count) {
        return UiText.get(
                count + (count == 1 ? " waypoint" : " waypoints"),
                count + " " + polishForm(count)
        );
    }

    static String others(int count, boolean polish) {
        if (!polish) return count + (count == 1 ? " other" : " others");
        if (count == 1) return "1 inny";
        int last = count % 10, lastTwo = count % 100;
        return count + (last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14) ? " inne" : " innych");
    }

    private static String polishForm(int count) {
        int absolute = Math.abs(count);
        if (absolute == 1) return "waypoint";
        int lastTwo = absolute % 100;
        int last = absolute % 10;
        if (last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14)) return "waypointy";
        return "waypointów";
    }
}
