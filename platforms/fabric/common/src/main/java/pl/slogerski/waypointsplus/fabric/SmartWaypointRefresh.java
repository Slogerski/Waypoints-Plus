package pl.slogerski.waypointsplus.fabric;

final class SmartWaypointRefresh {
    private static final long INTERVAL = 10_000_000_000L;
    private static final long VISIBILITY_INTERVAL = 125_000_000L;
    private long next, nextVisibility;
    private boolean pending = true;
    private boolean membershipChanged;

    boolean due(boolean enabled, boolean visibilityChanged, long now) {
        if (!enabled) { pending = true; membershipChanged = false; return false; }
        boolean scheduled = pending || now - next >= 0;
        if (!scheduled && !membershipChanged && (!visibilityChanged || now - nextVisibility < 0)) return false;
        if (scheduled) next = now + INTERVAL;
        nextVisibility = now + VISIBILITY_INTERVAL;
        pending = false;
        membershipChanged = false;
        return true;
    }

    void reset() { pending = true; }
    void membershipChanged() { membershipChanged = true; }
}
