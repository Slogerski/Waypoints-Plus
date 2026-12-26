package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import pl.slogerski.waypointsplus.core.Waypoint;

final class WaypointTeleport {
    private WaypointTeleport() { }

    static boolean available(Minecraft client, Waypoint waypoint) { return command(client, waypoint) != null; }

    static void teleport(Minecraft client, Waypoint waypoint) {
        String command = command(client, waypoint);
        if (command != null) {
            client.getConnection().sendCommand(command + " @s " + waypoint.x() + " " + waypoint.y() + " " + waypoint.z());
        }
    }

    private static String command(Minecraft client, Waypoint waypoint) {
        ClientPacketListener connection = client.getConnection();
        if (client.player == null || client.level == null || connection == null
                || !client.level.dimension().identifier().toString().equals(waypoint.dimension())) return null;
        if (hasCommand(connection, "teleport")) return "teleport";
        return hasCommand(connection, "tp") ? "tp" : null;
    }

    private static boolean hasCommand(ClientPacketListener connection, String name) {
        var parsed = connection.commandSuggestions().parse(name, connection.getSuggestionsProvider()).parseResults();
        var nodes = parsed.getContext().getNodes();
        return !nodes.isEmpty() && name.equals(nodes.getFirst().getNode().getName());
    }
}
