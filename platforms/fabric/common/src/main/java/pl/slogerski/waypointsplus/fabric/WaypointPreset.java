package pl.slogerski.waypointsplus.fabric;

import pl.slogerski.waypointsplus.core.Waypoint;

import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.UUID;

final class WaypointPreset {
    static final float MIN_SCALE = 0.25f;
    static final float MAX_SCALE = 8;
    static final String DEFAULT_ICON_ID = "c57198e2-e806-4fb2-8778-437366612d97";
    static final String SINGLE_ICON_ID = "40ab3b83-174c-4ffa-a745-8c74b2373349";
    static final String DESIGNED_ID = "d56e6920-4908-4b42-a864-242110272a88";
    String id;
    String name = "";
    String item = "minecraft:grass_block";
    String png = "";
    TextPart label = new TextPart(true, 0, 0, 1);
    TextPart distance = new TextPart(true, 0, 12, 1);
    TextPart coordinates = new TextPart(false, 0, 24, 1);
    TextPart profile = new TextPart(false, 0, 36, 1);
    boolean icon = false;
    boolean pngIcon = false;
    float iconX = -40;
    float iconY = 0;
    float iconScale = 1;
    Anchor iconHorizontal;
    Anchor iconVertical;
    boolean corners = true;
    boolean border = true;
    boolean background = true;
    boolean labelLinked = true;
    boolean distanceLinked = true;
    boolean coordinatesLinked = true;
    boolean profileLinked = true;
    boolean iconLinked = true;
    float borderSize = 1;
    float padding = 5;
    boolean favorite = false;
    transient boolean customized;

    WaypointPreset() {
        id = UUID.randomUUID().toString();
    }

    WaypointPreset(WaypointPreset source) {
        id = source.id;
        name = source.name;
        item = source.item;
        png = source.png;
        label = copy(source.label);
        distance = copy(source.distance);
        coordinates = copy(source.coordinates);
        profile = copy(source.profile);
        icon = source.icon;
        pngIcon = source.pngIcon;
        iconX = source.iconX;
        iconY = source.iconY;
        iconScale = source.iconScale;
        iconHorizontal = copy(source.iconHorizontal);
        iconVertical = copy(source.iconVertical);
        corners = source.corners;
        border = source.border;
        background = source.background;
        labelLinked = source.labelLinked;
        distanceLinked = source.distanceLinked;
        coordinatesLinked = source.coordinatesLinked;
        profileLinked = source.profileLinked;
        iconLinked = source.iconLinked;
        borderSize = source.borderSize;
        padding = source.padding;
        favorite = source.favorite;
        customized = source.customized;
    }

    private static Anchor copy(Anchor anchor) {
        return anchor == null ? null : new Anchor(anchor.target, anchor.edge, anchor.ownEdge, anchor.offset);
    }

    private static TextPart copy(TextPart part) {
        if (part == null) return null;
        TextPart result = new TextPart(part.enabled, part.x, part.y, part.scale);
        result.horizontal = copy(part.horizontal);
        result.vertical = copy(part.vertical);
        return result;
    }

    static WaypointPreset classic() {
        WaypointPreset preset = new WaypointPreset();
        preset.item = "minecraft:diamond";
        WaypointSettings settings = WaypointsPlusClient.config().settings();
        preset.distance.enabled = settings.showDistance;
        preset.coordinates.enabled = settings.showCoordinates;
        preset.background = settings.background;
        return preset;
    }

    static WaypointPreset defaultIcon() {
        WaypointPreset preset = classic();
        preset.id = DEFAULT_ICON_ID;
        preset.name = UiText.get("Default + Icon", "Domyślny + ikona");
        preset.item = "minecraft:painting";
        preset.icon = true;
        preset.iconLinked = false;
        preset.iconY = -9;
        return preset;
    }

    static WaypointPreset singleIcon() {
        WaypointPreset preset = new WaypointPreset();
        preset.id = SINGLE_ICON_ID;
        preset.name = "Single Icon";
        preset.item = "waypointsplus:exclamation";
        preset.label.enabled = false;
        preset.distance.x = 0.6671876f;
        preset.distance.y = 16.005842f;
        preset.icon = true;
        preset.iconX = -7.128482f;
        preset.iconY = -6.3678603f;
        preset.border = false;
        preset.labelLinked = false;
        preset.coordinatesLinked = false;
        preset.profileLinked = false;
        preset.iconLinked = false;
        preset.padding = 0;
        return preset;
    }

    static WaypointPreset designed() {
        WaypointPreset preset = new WaypointPreset();
        preset.id = DESIGNED_ID;
        preset.name = "Designed";
        preset.item = "waypointsplus:heart";
        preset.label = new TextPart(true, 0, 0, 1);
        preset.distance = new TextPart(true, -0.11119853f, 0.9129925f, 0.8f);
        preset.distance.vertical = new Anchor(5, 2, 3, -0.5536284f);
        preset.coordinates = new TextPart(true, 0.19271216f, 25.38925f, 0.6f);
        preset.coordinates.vertical = new Anchor(5, 3, 2, 2.1946318f);
        preset.icon = true;
        preset.iconX = -9.896601f;
        preset.iconY = -21.466366f;
        preset.iconScale = 1.2f;
        preset.iconVertical = new Anchor(5, 2, 3, -7.8271127f);
        preset.border = false;
        preset.distanceLinked = false;
        preset.coordinatesLinked = false;
        preset.profileLinked = false;
        preset.iconLinked = false;
        preset.padding = 2;
        preset.favorite = true;
        return preset;
    }

    static boolean builtIn(String id) {
        return "default".equals(id) || DEFAULT_ICON_ID.equals(id) || SINGLE_ICON_ID.equals(id) || DESIGNED_ID.equals(id);
    }

    static boolean editable(String id) { return !"default".equals(id) && !DEFAULT_ICON_ID.equals(id); }

    static String classicDisplayName() { return UiText.get("Fastest", "Najwydajniejszy"); }

    String displayName() { return "default".equals(id) ? classicDisplayName() : name; }

    static WaypointPreset factoryPreset(String id) {
        return switch (id) {
            case "default" -> {
                WaypointPreset preset = classic();
                preset.id = id;
                preset.name = "Default";
                yield preset;
            }
            case DEFAULT_ICON_ID -> defaultIcon();
            case SINGLE_ICON_ID -> singleIcon();
            case DESIGNED_ID -> designed();
            default -> throw new IllegalArgumentException("Unknown built-in preset");
        };
    }

    boolean classicIcon() { return DEFAULT_ICON_ID.equals(id) && !customized; }

    boolean valid() {
        if (!Waypoint.validPresetId(id) || name == null || name.isBlank()
                || name.length() > 64 || name.chars().anyMatch(Character::isISOControl)) return false;
        return WaypointPresetStore.validItemId(item) && png != null
                && label != null && label.valid() && distance != null && distance.valid()
                && coordinates != null && coordinates.valid() && profile != null && profile.valid()
                && position(iconX) && position(iconY) && scale(iconScale)
                && range(borderSize, 0.5f, 8) && range(padding, 0, 32)
                && (!icon || !pngIcon || !png.isEmpty()) && (png.isEmpty() || validPng(png)) && WaypointPresetLayout.valid(this);
    }

    static String displayItem(String item) {
        return PresetIcons.find(item) == null && WaypointPresetStore.itemExists(item) ? item : "minecraft:diamond";
    }

    boolean hasIconChoice() {
        return icon && !pngIcon && WaypointPresetStore.validItem(item);
    }

    float partScale(int index) { return index == 4 ? iconScale : part(index).scale; }

    void setPartScale(int index, float value) {
        if (index == 4) iconScale = value;
        else part(index).scale = value;
    }

    boolean linked(int index) {
        return switch (index) {
            case 0 -> labelLinked;
            case 1 -> distanceLinked;
            case 2 -> coordinatesLinked;
            case 3 -> profileLinked;
            default -> iconLinked;
        };
    }

    TextPart part(int index) {
        return switch (index) {
            case 0 -> label;
            case 1 -> distance;
            case 2 -> coordinates;
            default -> profile;
        };
    }

    Anchor anchor(int index, int axis) {
        return index == 4 ? (axis == 0 ? iconHorizontal : iconVertical)
                : (axis == 0 ? part(index).horizontal : part(index).vertical);
    }

    void setAnchor(int index, int axis, Anchor anchor) {
        if (index == 4) {
            if (axis == 0) iconHorizontal = anchor; else iconVertical = anchor;
        } else {
            if (axis == 0) part(index).horizontal = anchor; else part(index).vertical = anchor;
        }
    }

    void setLinked(int index, boolean linked) {
        if (linked(index) != linked) toggleLinked(index);
    }

    void toggleLinked(int index) {
        switch (index) {
            case 0 -> labelLinked = !labelLinked;
            case 1 -> distanceLinked = !distanceLinked;
            case 2 -> coordinatesLinked = !coordinatesLinked;
            case 3 -> profileLinked = !profileLinked;
            default -> iconLinked = !iconLinked;
        }
    }

    static boolean validPng(String encoded) {
        if (encoded == null || encoded.length() > 44000) return false;
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded);
            if (bytes.length < 33 || bytes.length > 32768) return false;
            ByteBuffer header = ByteBuffer.wrap(bytes);
            if (header.getLong() != 0x89504E470D0A1A0AL || header.getInt() != 13
                    || header.getInt() != 0x49484452) return false;
            int width = header.getInt();
            int height = header.getInt();
            return width == height && (width == 16 || width == 32 || width == 64);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    static boolean position(float value) {
        return range(value, -512, 512);
    }

    static boolean scale(float value) {
        return range(value, MIN_SCALE, MAX_SCALE);
    }

    static boolean range(float value, float minimum, float maximum) {
        return Float.isFinite(value) && value >= minimum && value <= maximum;
    }

    static final class Anchor {
        int target;
        int edge;
        int ownEdge;
        float offset;

        Anchor(int target, int edge, int ownEdge, float offset) {
            this.target = target;
            this.edge = edge;
            this.ownEdge = ownEdge;
            this.offset = offset;
        }

        boolean valid(int axis) {
            return target >= 0 && target <= 5 && edge >= 0 && edge <= 3 && ownEdge >= 0 && ownEdge <= 3
                    && edge / 2 == axis && ownEdge / 2 == axis && position(offset);
        }
    }

    static final class TextPart {
        boolean enabled;
        float x;
        float y;
        float scale;
        Anchor horizontal;
        Anchor vertical;

        TextPart(boolean enabled, float x, float y, float scale) {
            this.enabled = enabled;
            this.x = x;
            this.y = y;
            this.scale = scale;
        }

        boolean valid() {
            return position(x) && position(y) && WaypointPreset.scale(scale);
        }
    }
}
