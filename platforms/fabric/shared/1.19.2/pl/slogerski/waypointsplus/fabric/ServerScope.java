package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.MinecraftClient;
import net.minecraft.util.WorldSavePath;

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
        MinecraftClient client = MinecraftClient.getInstance();
        var server = client.getCurrentServerEntry();
        if (server != null) {
            String address = server.address;
            if (address != null && address.equals(lastAddress)) return cachedKey;
            lastAddress = address;
            lastWorld = null;
            cachedKey = "server:" + normalize(address);
            return cachedKey;
        }
        var world = client.getServer();
        if (world != null) {
            if (world == lastWorld) return cachedKey;
            lastWorld = world;
            lastAddress = null;
            var folder = world.getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().getFileName();
            cachedKey = "singleplayer:" + (folder == null ? world.getSaveProperties().getLevelName() : folder);
            return cachedKey;
        }
        return "unknown";
    }

    static String legacySingleplayer() {
        var server = MinecraftClient.getInstance().getServer();
        return server == null ? null : "singleplayer:" + server.getSaveProperties().getLevelName();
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
