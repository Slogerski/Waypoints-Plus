package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;

final class WaypointScreenRouter {
    boolean showRecovery(DataBackups backups) {
        if (!backups.hasPending()) return false;
        var client = Minecraft.getInstance();
        var parent = client.gui.screen();
        boolean menu = parent instanceof net.minecraft.client.gui.screens.TitleScreen && client.isGameLoadFinished();
        if (!menu && (parent != null || client.player == null)) return false;
        var problem = menu ? backups.pollUpdate() : backups.poll();
        if (problem == null) return false;
        client.gui.setScreen(new RecoveryScreen(problem, () -> client.gui.setScreen(parent)));
        return true;
    }

    void openCreateWaypoint() {
        var minecraft = Minecraft.getInstance();
        minecraft.gui.setScreen(new CreateWaypointScreen(minecraft.gui.screen()));
    }

    void openWaypointManager() {
        Minecraft.getInstance().gui.setScreen(new WaypointManagerScreen(null));
    }

    void openAdvancedSettings() {
        Minecraft.getInstance().gui.setScreen(new WaypointSettingsScreen(null));
    }
}
