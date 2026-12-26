package pl.slogerski.waypointsplus.core;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public record Waypoint(UUID id, String name, String serverKey, String profile, String dimension,
                       int x, int y, int z, String colorArgb, String presetId, String iconId) {
    private static final Pattern PRESET_ID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", Pattern.CASE_INSENSITIVE);
    private static final Pattern ICON_ID = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+");

    public Waypoint {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        profile = profile == null || profile.isBlank() ? "Default" : profile;
        Objects.requireNonNull(dimension, "dimension");
        colorArgb = colorArgb == null ? "EE00F5FF" : colorArgb;
        if (!validPresetId(presetId)) presetId = "default";
        iconId = iconId != null && !iconId.isEmpty() && iconId.length() <= 256
                && !"air".equals(iconId) && !"minecraft:air".equals(iconId) && ICON_ID.matcher(iconId).matches()
                ? iconId : "";
    }

    public static boolean validPresetId(String id) {
        return "default".equals(id) || id != null && id.length() == 36 && PRESET_ID.matcher(id).matches();
    }

    public Waypoint(UUID id, String name, String serverKey, String profile, String dimension,
                    int x, int y, int z, String colorArgb) {
        this(id, name, serverKey, profile, dimension, x, y, z, colorArgb, "default", "");
    }

    public Waypoint(UUID id, String name, String serverKey, String dimension,
                    int x, int y, int z, String colorArgb) {
        this(id, name, serverKey, "Default", dimension, x, y, z, colorArgb);
    }

    public Waypoint withStyle(String presetId, String iconId) {
        return new Waypoint(id, name, serverKey, profile, dimension, x, y, z, colorArgb, presetId, iconId);
    }

    public Waypoint withScope(String serverKey, String profile) {
        return new Waypoint(id, name, serverKey, profile, dimension, x, y, z, colorArgb, presetId, iconId);
    }
}
