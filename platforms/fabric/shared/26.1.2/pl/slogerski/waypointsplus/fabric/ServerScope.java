package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

import java.util.Locale;

final class ServerScope {
    private static String lastAddress;
    private static Object lastWorld;
    private static String cachedKey;

    private ServerScope() { }

    static void reset() {
        lastAddress = cachedKey = null;
        lastWorld = null;
    }

    static String current() {
        Minecraft minecraft = Minecraft.getInstance();
        var server = minecraft.getCurrentServer();
        if (server != null) {
            String address = server.ip;
            if (address != null && address.equals(lastAddress)) return cachedKey;
            lastAddress = address;
            lastWorld = null;
            cachedKey = "server:" + normalize(address);
            return cachedKey;
        }
        var world = minecraft.getSingleplayerServer();
        if (world != null) {
            if (world == lastWorld) return cachedKey;
            lastWorld = world;
            lastAddress = null;
            var folder = world.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
            cachedKey = "singleplayer:" + (folder == null
                    ? world.getWorldData().getLevelName()
                    : folder);
            return cachedKey;
        }
        return "unknown";
    }

    static String legacySingleplayer() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? null : "singleplayer:" + server.getWorldData().getLevelName();
    }

    private static String normalize(String address) {
        if (address == null || address.isBlank()) return "unknown";
        String value = address.trim().toLowerCase(Locale.ROOT).replace("minecraft://", "").replace("mc://", "");
        int slash = value.indexOf('/');
        if (slash >= 0) value = value.substring(0, slash);
        if (value.endsWith(".")) value = value.substring(0, value.length() - 1);
        return value.contains(":") ? value : value + ":25565";
    }
}
