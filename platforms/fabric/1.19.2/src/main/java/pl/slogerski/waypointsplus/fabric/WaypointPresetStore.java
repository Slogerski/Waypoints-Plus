package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.registry.Registry;
import net.minecraft.util.Identifier;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Base64;

final class WaypointPresetStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("waypointsplus/presets.json");
    private static final int MAX_FILE_SIZE = WaypointStyleMigration.MAX_PRESET_BYTES;
    private static final int MAX_PRESETS = 67;
    private static final List<WaypointPreset> PRESETS = new ArrayList<>();
    private static final Map<String, WaypointPreset> OVERRIDES = new LinkedHashMap<>();
    private static long revision;
    private static long layoutRevision;
    private static boolean loaded;
    private static boolean writable = true;

    private WaypointPresetStore() { }

    static long revision() { return revision; }
    static long layoutRevision() { return layoutRevision; }

    static void initialize() { load(); }

    static boolean contains(String id) {
        if ("default".equals(id)) return true;
        for (WaypointPreset preset : PRESETS) if (preset.id.equals(id)) return true;
        return false;
    }

    static WaypointPreset find(String id) {
        if ("default".equals(id)) return null;
        WaypointPreset override = OVERRIDES.get(id);
        for (WaypointPreset preset : PRESETS) {
            if (!preset.id.equals(id)) continue;
            WaypointPreset result;
            if (override != null) result = copy(override);
            else if (WaypointPreset.DEFAULT_ICON_ID.equals(id)) result = WaypointPreset.defaultIcon();
            else result = copy(preset);
            result.customized = override != null;
            result.favorite = preset.favorite;
            return result;
        }
        return null;
    }

    static List<WaypointPreset> list() {
        load();
        List<WaypointPreset> result = new ArrayList<>();
        WaypointPreset defaults = WaypointPreset.factoryPreset("default");
        defaults.favorite = WaypointsPlusClient.config().settings().defaultPresetFavorite;
        result.add(defaults);
        WaypointPreset defaultIcon = find(WaypointPreset.DEFAULT_ICON_ID);
        if (defaultIcon != null) {
            defaultIcon.name = UiText.get("Default + Icon", "Domyślny + ikona");
            result.add(defaultIcon);
        }
        WaypointPreset singleIcon = find(WaypointPreset.SINGLE_ICON_ID);
        if (singleIcon != null) result.add(singleIcon);
        WaypointPreset designed = find(WaypointPreset.DESIGNED_ID);
        if (designed != null) result.add(designed);
        PRESETS.stream().filter(preset -> !WaypointPreset.builtIn(preset.id))
                .sorted(Comparator.comparing((WaypointPreset preset) -> !preset.favorite)
                .thenComparing(preset -> preset.name, String.CASE_INSENSITIVE_ORDER)).map(WaypointPresetStore::copy).forEach(result::add);
        result.sort(Comparator.comparing((WaypointPreset preset) -> !preset.favorite));
        return result;
    }

    static boolean canCreate() {
        load();
        return writable && PRESETS.size() < MAX_PRESETS;
    }

    static boolean save(WaypointPreset preset) {
        load();
        if (!writable || !WaypointPreset.editable(preset.id) || !preset.valid()) return false;
        if (WaypointPreset.builtIn(preset.id)) return saveBuiltIn(preset);
        List<WaypointPreset> next = new ArrayList<>(PRESETS);
        int index = -1;
        for (int i = 0; i < next.size(); i++) if (next.get(i).id.equals(preset.id)) index = i;
        if (index < 0) {
            if (next.size() >= MAX_PRESETS) return false;
            next.add(copy(preset));
        } else next.set(index, copy(preset));
        boolean saved = write(next, null);
        if (saved) layoutRevision++;
        return saved;
    }

    private static boolean saveBuiltIn(WaypointPreset preset) {
        WaypointPreset factory = WaypointPreset.factoryPreset(preset.id);
        WaypointPreset edited = copy(preset);
        edited.name = factory.name;
        edited.favorite = factory.favorite;
        Map<String, WaypointPreset> next = new LinkedHashMap<>(OVERRIDES);
        if (GSON.toJsonTree(factory).equals(GSON.toJsonTree(edited))) {
            if (next.remove(preset.id) == null) return true;
        } else {
            next.put(preset.id, edited);
        }
        boolean saved = write(PRESETS, next, null);
        if (saved) layoutRevision++;
        return saved;
    }

    static boolean remove(String id) {
        load();
        if (!writable || WaypointPreset.builtIn(id)) return false;
        List<WaypointPreset> next = new ArrayList<>(PRESETS);
        if (!next.removeIf(preset -> preset.id.equals(id))) return false;
        boolean saved = write(next, null);
        if (saved) layoutRevision++;
        return saved;
    }

    static boolean favorite(String id, boolean value) {
        load();
        for (WaypointPreset preset : PRESETS) {
            if (preset.id.equals(id)) {
                WaypointPreset changed = copy(preset);
                changed.favorite = value;
                List<WaypointPreset> next = new ArrayList<>(PRESETS);
                next.set(next.indexOf(preset), changed);
                return write(next, null);
            }
        }
        return false;
    }

    static WaypointPreset copy(WaypointPreset preset) {
        WaypointPreset result = GSON.fromJson(GSON.toJson(preset), WaypointPreset.class);
        result.customized = preset.customized;
        return result;
    }

    static String exportPreset(WaypointPreset preset) {
        if (!preset.valid()) throw new IllegalArgumentException();
        JsonObject root = new JsonObject();
        root.addProperty("format", "waypointsplus-preset");
        root.addProperty("schemaVersion", 1);
        root.add("preset", GSON.toJsonTree(preset));
        return GSON.toJson(root);
    }

    static WaypointPreset importPreset(String json) {
        if (json == null || json.length() > 65536 || !WaypointStyleMigration.shallowJson(json)) throw new IllegalArgumentException();
        JsonObject root = GSON.fromJson(json, JsonObject.class);
        if (root == null || !root.has("format") || !"waypointsplus-preset".equals(root.get("format").getAsString())
                || !root.has("schemaVersion") || root.get("schemaVersion").getAsInt() != 1) throw new IllegalArgumentException();
        WaypointPreset preset = GSON.fromJson(root.get("preset"), WaypointPreset.class);
        if (preset == null || !preset.valid()) throw new IllegalArgumentException();
        validateImage(preset);
        preset.id = UUID.randomUUID().toString();
        preset.favorite = false;
        return preset;
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        PRESETS.add(WaypointPreset.defaultIcon());
        PRESETS.add(WaypointPreset.singleIcon());
        PRESETS.add(WaypointPreset.designed());
        if (!Files.exists(FILE)) return;
        try {
            WaypointStyleMigration.PresetFile data = WaypointStyleMigration.read(FILE);
            StoredPresets stored = GSON.fromJson(data.root(), StoredPresets.class);
            if (stored == null || stored.presets == null
                    || stored.presets.size() > MAX_PRESETS) throw new IllegalArgumentException();
            HashSet<String> ids = new HashSet<>();
            for (WaypointPreset preset : stored.presets) {
                if (preset == null || !preset.valid() || "default".equals(preset.id) || !ids.add(preset.id)) {
                    throw new IllegalArgumentException();
                }
                validateImage(preset);
            }
            PRESETS.clear();
            PRESETS.addAll(stored.presets);
            for (int i = 0; i < PRESETS.size(); i++) {
                WaypointPreset preset = PRESETS.get(i);
                if (WaypointPreset.builtIn(preset.id)) {
                    WaypointPreset current = WaypointPreset.DEFAULT_ICON_ID.equals(preset.id)
                            ? WaypointPreset.defaultIcon() : WaypointPreset.SINGLE_ICON_ID.equals(preset.id)
                            ? WaypointPreset.singleIcon() : WaypointPreset.designed();
                    current.favorite = preset.favorite;
                    PRESETS.set(i, current);
                }
            }
            if (!ids.contains(WaypointPreset.DEFAULT_ICON_ID)) {
                if (PRESETS.size() >= MAX_PRESETS) throw new IllegalArgumentException();
                PRESETS.add(WaypointPreset.defaultIcon());
                ids.add(WaypointPreset.DEFAULT_ICON_ID);
            }
            if (!ids.contains(WaypointPreset.SINGLE_ICON_ID)) {
                if (PRESETS.size() >= MAX_PRESETS) throw new IllegalArgumentException();
                PRESETS.add(WaypointPreset.singleIcon());
                ids.add(WaypointPreset.SINGLE_ICON_ID);
            }
            if (!ids.contains(WaypointPreset.DESIGNED_ID)) {
                if (PRESETS.size() >= MAX_PRESETS) throw new IllegalArgumentException();
                PRESETS.add(WaypointPreset.designed());
                ids.add(WaypointPreset.DESIGNED_ID);
            }
            if (stored.builtInOverrides != null) {
                if (stored.builtInOverrides.size() > 4) throw new IllegalArgumentException();
                for (var entry : stored.builtInOverrides.entrySet()) {
                    if ("default".equals(entry.getKey())) continue;
                    WaypointPreset override = entry.getValue();
                    if (!WaypointPreset.builtIn(entry.getKey()) || override == null || !entry.getKey().equals(override.id)
                            || !override.valid()) throw new IllegalArgumentException();
                    validateImage(override);
                }
                OVERRIDES.putAll(stored.builtInOverrides);
            }
            if (data.schema() < WaypointStyleMigration.PRESET_SCHEMA && !write(PRESETS, data)) writable = false;
        } catch (IOException | RuntimeException exception) {
            OVERRIDES.clear();
            PRESETS.clear();
            PRESETS.add(WaypointPreset.defaultIcon());
            PRESETS.add(WaypointPreset.singleIcon());
            PRESETS.add(WaypointPreset.designed());
            writable = false;
            LoggerFactory.getLogger("waypointsplus").warn("Cannot read presets.json; writes blocked", exception);
        }
    }

    static boolean itemExists(String item) {
        Identifier id = item == null ? null : Identifier.tryParse(item);
        return id != null && Registry.ITEM.containsId(id);
    }

    static boolean validItemId(String item) {
        Identifier id = item == null || item.length() > 256 ? null : Identifier.tryParse(item);
        return id != null;
    }

    static boolean validItem(String item) {
        Identifier id = item == null || item.length() > 256 ? null : Identifier.tryParse(item);
        return id != null && !"minecraft:air".equals(id.toString());
    }

    private static boolean write(List<WaypointPreset> presets, WaypointStyleMigration.PresetFile legacy) {
        return write(presets, OVERRIDES, legacy);
    }

    private static boolean write(List<WaypointPreset> presets, Map<String, WaypointPreset> overrides,
                                 WaypointStyleMigration.PresetFile legacy) {
        Path temporary = FILE.resolveSibling("presets-" + UUID.randomUUID() + ".tmp");
        try {
            String json = GSON.toJson(new StoredPresets(WaypointStyleMigration.PRESET_SCHEMA, presets, overrides));
            if (json.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_SIZE) return false;
            Files.createDirectories(FILE.getParent());
            if (legacy != null) WaypointStyleMigration.preserve(FILE, legacy);
            Files.writeString(temporary, json);
            try {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
            List<WaypointPreset> saved = new ArrayList<>(presets);
            Map<String, WaypointPreset> savedOverrides = new LinkedHashMap<>(overrides);
            PRESETS.clear();
            PRESETS.addAll(saved);
            OVERRIDES.clear();
            OVERRIDES.putAll(savedOverrides);
            revision++;
            return true;
        } catch (IOException | RuntimeException exception) {
            LoggerFactory.getLogger("waypointsplus").warn("Cannot save presets.json", exception);
            return false;
        } finally {
            try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
        }
    }

    private static void validateImage(WaypointPreset preset) {
        if (preset.png.isEmpty()) return;
        try (NativeImage image = NativeImage.read(new java.io.ByteArrayInputStream(Base64.getDecoder().decode(preset.png)))) {
            int size = image.getWidth();
            if (size != image.getHeight() || (size != 16 && size != 32 && size != 64)) throw new IllegalArgumentException();
        } catch (IOException exception) {
            throw new IllegalArgumentException("Invalid preset PNG", exception);
        }
    }

    private static final class StoredPresets {
        private int schemaVersion;
        private List<WaypointPreset> presets;
        private Map<String, WaypointPreset> builtInOverrides;

        private StoredPresets() { }

        private StoredPresets(int schemaVersion, List<WaypointPreset> presets, Map<String, WaypointPreset> overrides) {
            this.schemaVersion = schemaVersion;
            this.presets = presets;
            this.builtInOverrides = overrides.isEmpty() ? null : overrides;
        }
    }
}
