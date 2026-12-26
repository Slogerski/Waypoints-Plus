package pl.slogerski.waypointsplus.fabric;

public final class GroupingRefreshCheck {
    private GroupingRefreshCheck() {
    }

    public static void main(String[] args) {
        SmartWaypointRefresh refresh = new SmartWaypointRefresh();
        require(refresh.due(true, false, 0), "Initial refresh");
        require(!refresh.due(true, true, 124_999_999L), "Visibility churn is limited");
        require(!refresh.due(true, false, 125_000_000L), "No work for a reverted visibility change");
        require(refresh.due(true, true, 125_000_001L), "Sustained change is handled");
        require(!refresh.due(true, true, 125_000_002L), "One refresh per visibility window");
        require(!refresh.due(true, false, 999_999_999L), "No early periodic refresh");
        refresh.membershipChanged();
        require(refresh.due(true, false, 1_000_000_000L), "Immediate membership refresh");
        require(!refresh.due(true, false, 1_000_000_001L), "Membership event consumed");
        refresh.membershipChanged();
        require(refresh.due(true, false, 9_000_000_000L), "Further membership refresh");
        require(refresh.due(true, false, 10_000_000_000L), "Periodic deadline is not postponed");
        require(!refresh.due(true, false, 19_999_999_999L), "Next periodic deadline");
        refresh.reset();
        require(refresh.due(true, false, 20_000_000_000L), "Explicit reset");
        require(!refresh.due(false, false, 21_000_000_000L), "Disabled grouping");
        require(refresh.due(true, false, 22_000_000_000L), "Re-enabled grouping");
        require(refresh.due(true, false, 32_000_000_000L), "Re-enabled periodic deadline");
    }

    private static void require(boolean result, String scenario) {
        if (!result) throw new AssertionError(scenario);
    }
}
