package pl.slogerski.waypointsplus.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import pl.slogerski.waypointsplus.core.WaypointNames;

public final class WaypointsPlusClient implements ClientModInitializer {
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("waypointsplus", "waypoints"));
    private static final String DEATH_COLOR = "EEFF405D";
    private final WaypointScreenRouter screens = new WaypointScreenRouter();
    private KeyBinding createWaypointKey;
    private KeyBinding manageWaypointsKey;
    private KeyBinding reloadWaypointsKey;
    private KeyBinding previousProfileKey;
    private KeyBinding nextProfileKey;
    private KeyBinding quickWaypointKey;
    private KeyBinding copyCurrentPositionKey;
    private KeyBinding toggleVisibilityKey;
    private KeyBinding toggleGroupingKey;
    private int lastPlayerX, lastPlayerY, lastPlayerZ;
    private boolean hasPlayerPosition;
    private boolean wasPlayerDead;
    private boolean clientStarted;
    private static WaypointConfigStore config;

    static WaypointConfigStore config() {
        return config;
    }

    @Override
    public void onInitializeClient() {
        config = new WaypointConfigStore();
        config.load();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> clientStarted = true);
        WaypointPresetStore.initialize();
        WaypointHudRenderer.register();
        createWaypointKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.create", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY));
        manageWaypointsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.manage", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, CATEGORY));
        reloadWaypointsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.reload", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        previousProfileKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.profile_previous", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT, CATEGORY));
        nextProfileKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.profile_next", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT, CATEGORY));
        quickWaypointKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.quick", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        copyCurrentPositionKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.copy_position", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        toggleVisibilityKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.toggle_visibility", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        toggleGroupingKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.waypointsplus.toggle_grouping", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (clientStarted && !config.languageStartupComplete() && client.getOverlay() == null && client.currentScreen != null) {
                config.readLanguageAtStartup(System.nanoTime());
            }
            WaypointHudRenderer.clearIfIdle();
            config.retryPendingWrites(client.player != null && client.world != null);
            if (screens.showRecovery(config.backups)) return;
            if (client.player != null) {
                var position = client.player.getBlockPos();
                lastPlayerX = position.getX();
                lastPlayerY = position.getY();
                lastPlayerZ = position.getZ();
                hasPlayerPosition = true;
                boolean playerDead = client.player.getHealth() <= 0.0F;
                if (playerDead && !wasPlayerDead && config.settings().deathWaypoints && client.world != null) {
                    config.addWaypointToProfile(WaypointNames.death(config.settings().language),
                            ServerScope.current(), "Death Waypoints",
                            client.world.getRegistryKey().getValue().toString(),
                            position.getX(), position.getY(), position.getZ(), DEATH_COLOR);
                }
                wasPlayerDead = playerDead;
            } else {
                wasPlayerDead = false;
            }
            while (createWaypointKey.wasPressed()) {
                screens.openCreateWaypoint();
            }
            while (manageWaypointsKey.wasPressed()) {
                screens.openWaypointManager();
            }
            while (reloadWaypointsKey.wasPressed()) {
                if (client.player == null) {
                    config.load();
                } else {
                    var position = client.player.getBlockPos();
                    config.reloadWithPlayerPosition(position.getX(), position.getY(), position.getZ());
                }
            }
            while (previousProfileKey.wasPressed()) config.shiftProfile(ServerScope.current(), -1);
            while (nextProfileKey.wasPressed()) config.shiftProfile(ServerScope.current(), 1);
            while (quickWaypointKey.wasPressed()) {
                if (client.player == null || client.world == null) continue;
                WaypointTransfer.Entry entry = QuickWaypointClipboard.parse(client.keyboard.getClipboard(),
                        client.world.getRegistryKey().getValue().toString(),
                        String.format("%08X", config.settings().markerArgb),
                        "pl".equals(config.settings().language));
                if (entry != null) config.addQuickWaypoint(ServerScope.current(), entry);
            }
            while (copyCurrentPositionKey.wasPressed()) {
                if (client.player == null) continue;
                var position = client.player.getBlockPos();
                client.keyboard.setClipboard(QuickWaypointClipboard.currentPosition(
                        position.getX(), position.getY(), position.getZ(),
                        "pl".equals(config.settings().language)));
            }
            while (toggleVisibilityKey.wasPressed()) {
                if (client.player != null && client.world != null) WaypointVisibility.toggle();
            }
            while (toggleGroupingKey.wasPressed()) {
                if (client.player != null && client.world != null) config.toggleGrouping();
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> config.close());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> config.ensureServerLoaded(ServerScope.current()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            WaypointVisibility.reset();
            while (toggleVisibilityKey.wasPressed()) { }
            while (toggleGroupingKey.wasPressed()) { }
            WaypointHudRenderer.invalidate();
            ServerScope.reset();
            config.flushPendingData();
            if (hasPlayerPosition) {
                config.savePlayerPosition(lastPlayerX, lastPlayerY, lastPlayerZ);
                hasPlayerPosition = false;
            }
        });
    }
}
