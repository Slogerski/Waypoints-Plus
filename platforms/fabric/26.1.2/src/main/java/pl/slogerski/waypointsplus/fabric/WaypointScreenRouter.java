package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;

final class WaypointScreenRouter {
    boolean showRecovery(DataBackups backups) {
        if (!backups.hasPending()) return false;
        var client = Minecraft.getInstance();
        var parent = client.screen;
        boolean menu = parent instanceof net.minecraft.client.gui.screens.TitleScreen && client.isGameLoadFinished();
        if (!menu && (parent != null || client.player == null)) return false;
        var problem = menu ? backups.pollUpdate() : backups.poll();
        if (problem == null) return false;
        client.setScreen(new RecoveryScreen(problem, () -> client.setScreen(parent)));
        return true;
    }

    void openCreateWaypoint() {
        var minecraft = Minecraft.getInstance();
        minecraft.setScreen(new CreateWaypointScreen(minecraft.screen));
    }

    void openWaypointManager() {
        Minecraft.getInstance().setScreen(new WaypointManagerScreen(null));
    }

    void openAdvancedSettings() {
        Minecraft.getInstance().setScreen(new WaypointSettingsScreen(null));
    }
}
