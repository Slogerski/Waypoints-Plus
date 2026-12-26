package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import pl.slogerski.waypointsplus.core.WaypointNames;

public final class WaypointsPlusClient implements ClientModInitializer {
    private static final String DEATH_COLOR = "EEFF405D";
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.parse("waypointsplus:waypoints"));
    private static WaypointConfigStore config;
    private final WaypointScreenRouter screens = new WaypointScreenRouter();
    private KeyMapping createWaypointKey;
    private KeyMapping manageWaypointsKey;
    private KeyMapping reloadWaypointsKey;
    private KeyMapping previousProfileKey;
    private KeyMapping nextProfileKey;
    private KeyMapping quickWaypointKey;
    private KeyMapping copyCurrentPositionKey;
    private KeyMapping toggleVisibilityKey;
    private KeyMapping toggleGroupingKey;
    private int lastPlayerX, lastPlayerY, lastPlayerZ;
    private boolean hasPlayerPosition;
    private boolean wasPlayerDead;
    private boolean clientStarted;

    static WaypointConfigStore config() { return config; }

    @Override
    public void onInitializeClient() {
        config = new WaypointConfigStore();
        config.load();
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> clientStarted = true);
        WaypointPresetStore.initialize();
        WaypointHudRenderer.register();
        createWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.create", InputConstants.Type.KEYBOARD, InputConstants.KEY_B, CATEGORY));
        manageWaypointsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.manage", InputConstants.Type.KEYBOARD, InputConstants.KEY_SEMICOLON, CATEGORY));
        reloadWaypointsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.reload", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
        previousProfileKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.profile_previous", InputConstants.Type.KEYBOARD, InputConstants.KEY_LEFT, CATEGORY));
        nextProfileKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.profile_next", InputConstants.Type.KEYBOARD, InputConstants.KEY_RIGHT, CATEGORY));
        quickWaypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.quick", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
        copyCurrentPositionKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.copy_position", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
        toggleVisibilityKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.toggle_visibility", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
        toggleGroupingKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.waypointsplus.toggle_grouping", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (clientStarted && !config.languageStartupComplete() && client.isGameLoadFinished()) {
                config.readLanguageAtStartup(System.nanoTime());
            }
            WaypointHudRenderer.clearIfIdle();
            config.retryPendingWrites(client.player != null && client.level != null);
            if (screens.showRecovery(config.backups)) return;
            if (client.player != null) {
                var position = client.player.blockPosition();
                lastPlayerX = position.getX();
                lastPlayerY = position.getY();
                lastPlayerZ = position.getZ();
                hasPlayerPosition = true;
                boolean playerDead = client.player.getHealth() <= 0.0F;
                if (playerDead && !wasPlayerDead && config.settings().deathWaypoints && client.level != null) {
                    config.addWaypointToProfile(WaypointNames.death(config.settings().language),
                            ServerScope.current(), "Death Waypoints",
                            client.level.dimension().identifier().toString(),
                            position.getX(), position.getY(), position.getZ(), DEATH_COLOR);
                }
                wasPlayerDead = playerDead;
            } else {
                wasPlayerDead = false;
            }
            while (createWaypointKey.consumeClick()) screens.openCreateWaypoint();
            while (manageWaypointsKey.consumeClick()) screens.openWaypointManager();
            while (reloadWaypointsKey.consumeClick()) {
                if (client.player == null) {
                    config.load();
                } else {
                    var position = client.player.blockPosition();
                    config.reloadWithPlayerPosition(position.getX(), position.getY(), position.getZ());
                }
            }
            while (previousProfileKey.consumeClick()) config.shiftProfile(ServerScope.current(), -1);
            while (nextProfileKey.consumeClick()) config.shiftProfile(ServerScope.current(), 1);
            while (quickWaypointKey.consumeClick()) {
                if (client.player == null || client.level == null) continue;
                WaypointTransfer.Entry entry = QuickWaypointClipboard.parse(client.keyboardHandler.getClipboard(),
                        client.level.dimension().identifier().toString(),
                        String.format("%08X", config.settings().markerArgb),
                        "pl".equals(config.settings().language));
                if (entry != null) config.addQuickWaypoint(ServerScope.current(), entry);
            }
            while (copyCurrentPositionKey.consumeClick()) {
                if (client.player == null) continue;
                var position = client.player.blockPosition();
                client.keyboardHandler.setClipboard(QuickWaypointClipboard.currentPosition(
                        position.getX(), position.getY(), position.getZ(),
                        "pl".equals(config.settings().language)));
            }
            while (toggleVisibilityKey.consumeClick()) {
                if (client.player != null && client.level != null) WaypointVisibility.toggle();
            }
            while (toggleGroupingKey.consumeClick()) {
                if (client.player != null && client.level != null) config.toggleGrouping();
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> config.close());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> config.ensureServerLoaded(ServerScope.current()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            WaypointVisibility.reset();
            while (toggleVisibilityKey.consumeClick()) { }
            while (toggleGroupingKey.consumeClick()) { }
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
