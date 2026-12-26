package pl.slogerski.waypointsplus.fabric;

final class WaypointScreenRouter {
    boolean showRecovery(DataBackups backups) {
        if (!backups.hasPending()) return false;
        var client = net.minecraft.client.MinecraftClient.getInstance();
        var parent = client.currentScreen;
        boolean menu = parent instanceof net.minecraft.client.gui.screen.TitleScreen && client.getOverlay() == null;
        if (!menu && (parent != null || client.player == null)) return false;
        var problem = menu ? backups.pollUpdate() : backups.poll();
        if (problem == null) return false;
        client.setScreen(new RecoveryScreen(problem, () -> client.setScreen(parent)));
        return true;
    }

    void openCreateWaypoint() {
        var client = net.minecraft.client.MinecraftClient.getInstance();
        client.setScreen(new CreateWaypointScreen(client.currentScreen));
    }

    void openWaypointManager() {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(new WaypointManagerScreen(null));
    }

    void openAdvancedSettings() {
        net.minecraft.client.MinecraftClient.getInstance().setScreen(new WaypointSettingsScreen(null));
    }
}
