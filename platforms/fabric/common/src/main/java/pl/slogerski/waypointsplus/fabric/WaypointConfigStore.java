package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.IOException;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class WaypointConfigStore {
    private static final int CURRENT_SCHEMA_VERSION = 1;
    private static final int MAX_RECENT_ICONS = 48;
    private static final Logger LOGGER = LoggerFactory.getLogger("Waypoints Plus");
    private static final Set<Path> REPORTED_WRITE_FAILURES = new HashSet<>();
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(Waypoint.class, new WaypointGsonAdapter())
            .setPrettyPrinting()
            .create();
    private static final WaypointFile WAYPOINTS = new WaypointFile(GSON);
    private static final Type WAYPOINT_LIST = new TypeToken<List<Waypoint>>() { }.getType();
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] FILE_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789".toCharArray();
    private final Path directory = FabricLoader.getInstance().getConfigDir().resolve("waypointsplus");
    private final Path waypointDirectory = directory.resolve("waypoints");
    private final Path waypointFile = directory.resolve("waypoints.json");
    private final Path settingsFile = directory.resolve("settings.json");
    private final Path profilesFile = directory.resolve("profiles.json");
    private final Path presetsFile = directory.resolve("presets.json");
    private final Path recentIconsFile = directory.resolve("recent-icons.json");
    private List<String> recentIconIds;
    private final WaypointSaveQueue saves = new WaypointSaveQueue(WaypointConfigStore::writeServerWaypoints);
    private final Map<Path, String> savedJson = new LinkedHashMap<>();
    private List<Waypoint> waypoints = new ArrayList<>();
    private List<Waypoint> legacyWaypoints = new ArrayList<>();
    private Map<String, ServerProfiles> profiles = new LinkedHashMap<>();
    private WaypointSettings settings = new WaypointSettings();
    private LanguageSettings languages;
    private boolean savedLanguage;
    private PlayerSnapshot playerSnapshot;
    private String loadedServerKey;
    private Path loadedWaypointFile;
    private long waypointRevision;
    private boolean settingsWritable = true;
    private boolean profilesWritable = true;
    private boolean metadataWritable = true;
    private boolean waypointWritable = true;
    private boolean settingsSavePending;
    private boolean languageSavePending;
    private boolean profilesSavePending;
    private boolean metadataSavePending;
    private boolean recentIconsSavePending;
    private long lastPersistenceRetry;

    List<Waypoint> waypoints() {
        return waypoints(ServerScope.current());
    }

    List<Waypoint> waypoints(String serverKey) {
        ensureServerLoaded(serverKey);
        return waypoints;
    }

    WaypointSettings settings() { return settings; }

    List<PresetIcons.Entry> recentIcons() {
        return recentIconIds().stream().map(PresetIcons::find).filter(java.util.Objects::nonNull).toList();
    }

    private List<String> recentIconIds() {
        if (recentIconIds != null) return recentIconIds;
        List<String> loaded = new ArrayList<>();
        if (Files.isRegularFile(recentIconsFile)) {
            try (var stream = Files.newInputStream(recentIconsFile)) {
                byte[] bytes = stream.readNBytes(8193);
                if (bytes.length <= 8192) {
                    String json = new String(bytes, StandardCharsets.UTF_8);
                    if (WaypointStyleMigration.shallowJson(json)) {
                        JsonElement root = JsonParser.parseString(json);
                        if (root.isJsonArray()) {
                            for (JsonElement value : root.getAsJsonArray()) {
                                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) continue;
                                String id = value.getAsString();
                                if (WaypointPresetStore.validItemId(id) && !loaded.contains(id)) loaded.add(id);
                                if (loaded.size() == MAX_RECENT_ICONS) break;
                            }
                        }
                    }
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }
        recentIconIds = List.copyOf(loaded);
        return recentIconIds;
    }

    void rememberIcon(PresetIcons.Entry icon) {
        List<String> history = recentIconIds();
        if (!history.isEmpty() && history.get(0).equals(icon.id())) return;
        List<String> next = new ArrayList<>(MAX_RECENT_ICONS);
        next.add(icon.id());
        for (String id : history) {
            if (next.size() == MAX_RECENT_ICONS) break;
            if (!id.equals(icon.id())) next.add(id);
        }
        recentIconIds = List.copyOf(next);
        saveRecentIcons();
    }

    private void saveRecentIcons() {
        recentIconsSavePending = !write(recentIconsFile, GSON.toJson(recentIconIds));
    }

    String languageLabel() {
        if (!"ogulniega".equals(languages.mode())) return UiText.get("Language: English", "Język: polski");
        return UiText.get("Language: Ogulniega", "Język: Ogulniega") + (languages.isOgulniegaPresent() ? ""
                : UiText.get(" (Unavailable)", " (Niedostępna)"));
    }

    void cycleLanguage() {
        languages.cycle();
        settings.language = languages.language();
        saveLanguage();
    }

    void resetLanguage() {
        languages.reset();
        settings.language = languages.language();
        saveLanguage();
    }

    boolean languageStartupComplete() { return languages == null || languages.isStartupComplete(); }

    void readLanguageAtStartup(long now) {
        if (!languages.readAtStartup(now)) return;
        settings.language = languages.language();
        saveLanguage();
    }

    void refreshLanguage() {
        if (!languages.refreshOnOpen()) return;
        settings.language = languages.language();
        saveLanguage();
    }

    private void initializeLanguage() {
        if (languages == null) {
            languages = new LanguageSettings(directory.resolve("language.json"), settings.language,
                    savedLanguage || !settingsWritable,
                    new OgulniegaLanguage(FabricLoader.getInstance().isModLoaded("ogulniega-mod")));
        }
        settings.language = languages.language();
    }

    private void saveLanguage() {
        if (!settingsWritable) return;
        languageSavePending = true;
        try {
            JsonObject saved = JsonParser.parseString(readJson(settingsFile)).getAsJsonObject();
            requireSupportedSchema(saved);
            saved.addProperty("language", settings.language);
            languageSavePending = !write(settingsFile, GSON.toJson(saved));
        } catch (IOException | RuntimeException exception) {
            synchronized (REPORTED_WRITE_FAILURES) {
                if (REPORTED_WRITE_FAILURES.add(settingsFile)) LOGGER.warn("Could not update the saved interface language", exception);
            }
        }
    }

    long waypointRevision() { return waypointRevision; }

    UUID addWaypoint(String name, String serverKey, String dimension, int x, int y, int z, String colorArgb,
                     String presetId, String iconId) {
        return addWaypointToProfile(name, serverKey, activeProfile(serverKey), dimension, x, y, z, colorArgb,
                presetId, iconId);
    }

    UUID addWaypointToProfile(String name, String serverKey, String profile, String dimension,
                              int x, int y, int z, String colorArgb) {
        return addWaypointToProfile(name, serverKey, profile, dimension, x, y, z, colorArgb, "default", "");
    }

    private UUID addWaypointToProfile(String name, String serverKey, String profile, String dimension,
                                      int x, int y, int z, String colorArgb, String presetId, String iconId) {
        ensureServerLoaded(serverKey);
        if (!waypointWritable || !profilesWritable) return null;
        ServerProfiles state = profileState(serverKey);
        if (!state.names.contains(profile)) {
            state.names.add(profile);
            saveProfiles();
        }
        UUID id = UUID.randomUUID();
        waypoints.add(new Waypoint(id, name, normalizeServerKey(serverKey), profile,
                dimension, x, y, z, colorArgb, presetId, iconId));
        saveWaypoints();
        return id;
    }

    List<String> profiles(String serverKey) { return List.copyOf(profileState(serverKey).names); }

    String activeProfile(String serverKey) {
        ServerProfiles state = profileState(serverKey);
        return state.names.get(state.activeIndex);
    }

    int activeProfileIndex(String serverKey) { return profileState(serverKey).activeIndex; }

    void selectProfile(String serverKey, int index) {
        if (!profilesWritable) return;
        ServerProfiles state = profileState(serverKey);
        int selected = Math.max(0, Math.min(index, state.names.size() - 1));
        if (selected == state.activeIndex) return;
        state.activeIndex = selected;
        saveProfiles();
    }

    void shiftProfile(String serverKey, int delta) {
        if (!profilesWritable) return;
        ServerProfiles state = profileState(serverKey);
        if (state.names.size() < 2) return;
        state.activeIndex = Math.floorMod(state.activeIndex + delta, state.names.size());
        saveProfiles();
    }

    void addProfile(String serverKey, String name) {
        if (!profilesWritable) return;
        String clean = name.trim();
        if (clean.isEmpty()) throw new IllegalArgumentException();
        ServerProfiles state = profileState(serverKey);
        if (state.names.stream().anyMatch(existing -> existing.equalsIgnoreCase(clean))) {
            throw new IllegalArgumentException();
        }
        state.names.add(clean);
        state.activeIndex = state.names.size() - 1;
        saveProfiles();
    }

    void renameProfile(String serverKey, String oldName, String newName) {
        ensureServerLoaded(serverKey);
        if (!waypointWritable || !profilesWritable) return;
        String clean = newName.trim();
        if (clean.isEmpty() || "Default".equals(oldName)) throw new IllegalArgumentException();
        ServerProfiles state = profileState(serverKey);
        int index = state.names.indexOf(oldName);
        if (index < 0 || state.names.stream().anyMatch(existing ->
                !existing.equals(oldName) && existing.equalsIgnoreCase(clean))) throw new IllegalArgumentException();
        state.names.set(index, clean);
        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint waypoint = waypoints.get(i);
            if (oldName.equals(waypoint.profile())) {
                waypoints.set(i, waypoint.withScope(waypoint.serverKey(), clean));
            }
        }
        saveProfiles();
        saveWaypointsNow();
    }

    void removeProfile(String serverKey, String name) {
        ensureServerLoaded(serverKey);
        if (!waypointWritable || !profilesWritable) return;
        if ("Default".equals(name)) return;
        ServerProfiles state = profileState(serverKey);
        int index = state.names.indexOf(name);
        if (index < 0) return;
        state.names.remove(index);
        if (state.activeIndex > index) state.activeIndex--;
        else if (state.activeIndex == index) state.activeIndex = Math.max(0, index - 1);
        normalizeProfile(state);
        waypoints.removeIf(waypoint -> name.equals(waypoint.profile()));
        saveProfiles();
        saveWaypointsNow();
    }

    private void claimLegacy(String key) {
        if ("unknown".equals(key) || "server:unknown".equals(key)) return;
        if (legacyWaypoints.stream().noneMatch(waypoint -> isUnscoped(waypoint) || key.equals(waypoint.serverKey()))) return;
        ensureServerLoaded(key);
        if (!waypointWritable || !profilesWritable || !metadataWritable
                || saves.latest(loadedWaypointFile) != null) return;
        boolean scoped = false;
        for (int i = 0; i < legacyWaypoints.size(); i++) {
            Waypoint waypoint = legacyWaypoints.get(i);
            if (!isUnscoped(waypoint)) continue;
            legacyWaypoints.set(i, waypoint.withScope(key, waypoint.profile()));
            scoped = true;
        }
        if (scoped) {
            saveMetadata();
            if (metadataSavePending) return;
        }
        Set<UUID> ids = new HashSet<>();
        for (Waypoint waypoint : waypoints) ids.add(waypoint.id());
        ServerProfiles state = profileState(key);
        boolean changed = false;
        for (Waypoint waypoint : legacyWaypoints) {
            if (!key.equals(waypoint.serverKey())) continue;
            if (ids.add(waypoint.id())) {
                waypoints.add(waypoint);
                changed = true;
            }
            if (!state.names.contains(waypoint.profile())) state.names.add(waypoint.profile());
        }
        if (changed && !saveWaypointsNow()) return;
        if (!saveProfiles()) return;
        legacyWaypoints.removeIf(waypoint -> key.equals(waypoint.serverKey()));
        saveMetadata();
    }

    private static boolean isUnscoped(Waypoint waypoint) {
        return waypoint.serverKey() == null || waypoint.serverKey().isBlank();
    }

    boolean updateWaypoint(Waypoint updated) {
        ensureServerLoaded(updated.serverKey());
        if (!waypointWritable) return false;
        for (int i = 0; i < waypoints.size(); i++) {
            if (waypoints.get(i).id().equals(updated.id())) {
                if (waypoints.get(i).equals(updated)) return true;
                waypoints.set(i, updated);
                saveWaypoints();
                return true;
            }
        }
        return false;
    }

    void removeWaypoint(UUID id) {
        ensureServerLoaded(ServerScope.current());
        if (!waypointWritable) return;
        if (waypoints.removeIf(waypoint -> waypoint.id().equals(id))) saveWaypoints();
    }

    void removeWaypoints(java.util.Set<UUID> ids) {
        ensureServerLoaded(ServerScope.current());
        if (!waypointWritable) return;
        if (!ids.isEmpty() && waypoints.removeIf(waypoint -> ids.contains(waypoint.id()))) saveWaypoints();
    }

    ImportResult importWaypoints(String serverKey, String profile, WaypointPresetTransfer.Payload imported) {
        ensureServerLoaded(serverKey);
        if (!waypointWritable) return new ImportResult(0, false);
        Set<ImportKey> existingEntries = new HashSet<>();
        for (Waypoint existing : waypoints) {
            if (profile.equals(existing.profile())) {
                WaypointTransfer.Entry entry = new WaypointTransfer.Entry(existing.name(), existing.x(), existing.y(), existing.z(),
                        existing.dimension(), existing.colorArgb().replace("#", "").toUpperCase(java.util.Locale.ROOT));
                existingEntries.add(new ImportKey(entry, new WaypointPresetTransfer.Selection(existing.presetId(), existing.iconId())));
            }
        }
        int added = 0;
        for (int i = 0; i < imported.entries().size(); i++) {
            WaypointTransfer.Entry entry = imported.entries().get(i);
            WaypointPresetTransfer.Selection preset = imported.selections().get(i);
            if (!existingEntries.add(new ImportKey(entry, preset))) continue;
            UUID id = UUID.randomUUID();
            waypoints.add(new Waypoint(id, entry.name(), normalizeServerKey(serverKey), profile,
                    entry.dimension(), entry.x(), entry.y(), entry.z(), entry.colorArgb(), preset.preset(), preset.item()));
            added++;
        }
        return new ImportResult(added, added == 0 || saveWaypointsNow());
    }

    record ImportResult(int added, boolean saved) { }
    private record ImportKey(WaypointTransfer.Entry entry, WaypointPresetTransfer.Selection preset) { }

    boolean addQuickWaypoint(String serverKey, WaypointTransfer.Entry entry) {
        ensureServerLoaded(serverKey);
        if (!waypointWritable) return false;
        String profile = activeProfile(serverKey);
        for (Waypoint existing : waypoints) {
            if (profile.equals(existing.profile()) && entry.name().equals(existing.name())
                    && entry.x() == existing.x() && entry.y() == existing.y() && entry.z() == existing.z()
                    && entry.dimension().equals(existing.dimension())) return false;
        }
        waypoints.add(new Waypoint(UUID.randomUUID(), entry.name(), normalizeServerKey(serverKey), profile,
                entry.dimension(), entry.x(), entry.y(), entry.z(), entry.colorArgb(),
                PresetPreferences.defaultId(settings), ""));
        saveWaypoints();
        return true;
    }

    void load() {
        if (!flushPendingData()) return;
        savedJson.clear();
        String reloadServer = loadedServerKey;
        loadedServerKey = null;
        loadedWaypointFile = null;
        waypoints = new ArrayList<>();
        waypointRevision++;
        legacyWaypoints = new ArrayList<>();
        settingsWritable = true;
        profilesWritable = true;
        metadataWritable = true;
        waypointWritable = true;
        try {
            Files.createDirectories(waypointDirectory);
            WaypointProfileRecovery.restoreMissingFileLinks(waypointDirectory, profilesFile);
            try {
                loadSettings();
            } catch (IOException | RuntimeException ignored) {
                settings = new WaypointSettings();
                settingsWritable = false;
            }
            try {
                loadProfiles();
            } catch (IOException | RuntimeException ignored) {
                profiles = new LinkedHashMap<>();
                profilesWritable = false;
            }
            List<Waypoint> oldWaypoints;
            try {
                oldWaypoints = readMetadata();
            } catch (IOException | RuntimeException ignored) {
                oldWaypoints = new ArrayList<>();
                metadataWritable = false;
            }
            normalizeProfiles();
            if (profilesWritable) migrateLegacyWaypoints(oldWaypoints);
            else legacyWaypoints.addAll(oldWaypoints);
            settings.sanitize();
            initializeLanguage();
            if (settingsWritable) saveSettings();
            boolean profilesSaved = !profilesWritable || saveProfiles();
            if (metadataWritable && profilesSaved) saveMetadata();
            else if (metadataWritable) metadataSavePending = true;
            if (reloadServer != null) ensureServerLoaded(reloadServer);
        } catch (IOException | RuntimeException ignored) {
            waypoints = new ArrayList<>();
            legacyWaypoints = new ArrayList<>();
            loadedServerKey = null;
            loadedWaypointFile = null;
            settingsWritable = false;
            profilesWritable = false;
            metadataWritable = false;
            waypointWritable = false;
        } finally {
            initializeLanguage();
        }
    }

    void saveSettings() {
        if (languages != null) settings.language = languages.language();
        settings.sanitize();
        if (!settingsWritable) return;
        settingsSavePending = !write(settingsFile, GSON.toJson(settings));
    }

    void reloadWithPlayerPosition(int x, int y, int z) {
        load();
        ensureServerLoaded(ServerScope.current());
        savePlayerPosition(x, y, z);
    }

    void savePlayerPosition(int x, int y, int z) {
        if (!metadataWritable) return;
        playerSnapshot = new PlayerSnapshot(x, y, z);
        saveMetadata();
    }

    void ensureServerLoaded(String serverKey) {
        String key = normalizeServerKey(serverKey);
        if (key.equals(loadedServerKey) && loadedWaypointFile != null) return;
        if (!profilesWritable) {
            loadedServerKey = key;
            loadedWaypointFile = null;
            waypoints = new ArrayList<>();
            waypointWritable = false;
            waypointRevision++;
            return;
        }
        ServerProfiles state = profileState(key);
        try {
            Files.createDirectories(waypointDirectory);
            Path file = resolveServerFile(state.file);
            if (file == null) {
                createFreshServerFile(key);
                return;
            }
            WaypointSaveQueue.Snapshot pending = saves.latest(file);
            if (pending != null) {
                if (!key.equals(pending.serverKey())) {
                    bindUnreadableServerFile(key, file);
                    return;
                }
                loadedServerKey = key;
                loadedWaypointFile = file;
                waypoints = new ArrayList<>(pending.waypoints());
                waypointWritable = true;
                waypointRevision++;
                return;
            }
            if (Files.notExists(file)) {
                loadedServerKey = key;
                loadedWaypointFile = file;
                waypoints = new ArrayList<>();
                waypointWritable = true;
                waypointRevision++;
                saveWaypoints();
                return;
            }
            if (!Files.isRegularFile(file)) {
                bindUnreadableServerFile(key, file);
                return;
            }
            ServerWaypoints stored = readServerWaypoints(file);
            List<Waypoint> loaded = stored.waypoints();
            boolean rekeyed = rekeyWaypoints(loaded, key);
            loadedServerKey = key;
            loadedWaypointFile = file;
            waypoints = loaded;
            waypointWritable = stored.writable();
            if (waypointWritable && (rekeyed || stored.legacy())) persistWaypoints(file, key, loaded);
            waypointRevision++;
        } catch (IOException | RuntimeException ignored) {
            bindUnreadableServerFile(key, resolveServerFile(state.file));
        }
    }

    private void bindUnreadableServerFile(String serverKey, Path file) {
        loadedServerKey = normalizeServerKey(serverKey);
        loadedWaypointFile = file;
        waypoints = new ArrayList<>();
        waypointWritable = false;
        waypointRevision++;
    }

    private void createFreshServerFile(String serverKey) {
        String key = normalizeServerKey(serverKey);
        ServerProfiles state = profileState(key);
        state.file = newServerFileName();
        loadedServerKey = key;
        loadedWaypointFile = waypointDirectory.resolve(state.file);
        waypoints = new ArrayList<>();
        waypointWritable = true;
        saveProfiles();
        saveWaypoints();
    }

    private List<Waypoint> readMetadata() throws IOException {
        if (!Files.isRegularFile(waypointFile)) return new ArrayList<>();
        JsonElement root = JsonParser.parseString(readJson(waypointFile));
        JsonElement entries = root;
        if (!root.isJsonArray()) {
            JsonObject object = root.getAsJsonObject();
            requireSupportedSchema(object);
            playerSnapshot = readPlayerSnapshot(object.get("Player"));
            if (!object.has("waypoints")) return new ArrayList<>();
            entries = object.get("waypoints");
        }
        List<Waypoint> loaded = GSON.fromJson(entries, WAYPOINT_LIST);
        if (loaded == null) return new ArrayList<>();
        WaypointStyleMigration.apply(presetsFile, loaded);
        return loaded;
    }

    private void loadSettings() throws IOException {
        if (!Files.isRegularFile(settingsFile)) return;
        JsonElement json = JsonParser.parseString(readJson(settingsFile));
        WaypointSettings loaded = GSON.fromJson(json, WaypointSettings.class);
        if (loaded != null) {
            if (loaded.schemaVersion > CURRENT_SCHEMA_VERSION) throw new IOException("Unsupported settings schema");
            settings = loaded;
            JsonElement language = json.getAsJsonObject().get("language");
            savedLanguage = language != null && language.isJsonPrimitive() && language.getAsJsonPrimitive().isString()
                    && ("en".equals(language.getAsString()) || "pl".equals(language.getAsString()));
        }
    }

    private void loadProfiles() throws IOException {
        if (!Files.isRegularFile(profilesFile)) return;
        Type type = new TypeToken<Map<String, ServerProfiles>>() { }.getType();
        Map<String, ServerProfiles> loaded = GSON.fromJson(readJson(profilesFile), type);
        if (loaded != null) {
            for (ServerProfiles state : loaded.values()) {
                if (state == null) throw new IOException("Invalid profile");
                if (state.schemaVersion > CURRENT_SCHEMA_VERSION) {
                    throw new IOException("Unsupported profiles schema");
                }
            }
            profiles = new LinkedHashMap<>(loaded);
        }
    }

    private void migrateLegacyWaypoints(List<Waypoint> oldWaypoints) {
        Map<String, List<Waypoint>> byServer = new LinkedHashMap<>();
        for (Waypoint waypoint : oldWaypoints) {
            if (isUnscoped(waypoint)) {
                legacyWaypoints.add(waypoint);
            } else {
                byServer.computeIfAbsent(normalizeServerKey(waypoint.serverKey()), ignored -> new ArrayList<>())
                        .add(waypoint);
            }
        }
        for (Map.Entry<String, List<Waypoint>> entry : byServer.entrySet()) {
            String key = entry.getKey();
            ServerProfiles state = profileState(key);
            List<Waypoint> merged = new ArrayList<>();
            Path file = resolveServerFile(state.file);
            if (file != null && !Files.notExists(file)) {
                if (!Files.isRegularFile(file)) {
                    legacyWaypoints.addAll(entry.getValue());
                    continue;
                }
                try {
                    ServerWaypoints stored = readServerWaypoints(file);
                    if (!stored.writable()) {
                        legacyWaypoints.addAll(entry.getValue());
                        continue;
                    }
                    merged.addAll(stored.waypoints());
                } catch (IOException | RuntimeException ignored) {
                    legacyWaypoints.addAll(entry.getValue());
                    continue;
                }
            }
            String previousFile = state.file;
            if (file == null) {
                state.file = newServerFileName();
                file = waypointDirectory.resolve(state.file);
            }
            Set<UUID> ids = new HashSet<>();
            for (Waypoint waypoint : merged) ids.add(waypoint.id());
            for (Waypoint waypoint : entry.getValue()) {
                if (ids.add(waypoint.id())) merged.add(waypoint);
                if (!state.names.contains(waypoint.profile())) state.names.add(waypoint.profile());
            }
            if (!writeServerWaypoints(file, merged)) {
                state.file = previousFile;
                legacyWaypoints.addAll(entry.getValue());
            }
        }
    }

    private static boolean rekeyWaypoints(List<Waypoint> loaded, String serverKey) {
        boolean changed = false;
        for (int i = 0; i < loaded.size(); i++) {
            Waypoint waypoint = loaded.get(i);
            if (serverKey.equals(waypoint.serverKey())) continue;
            loaded.set(i, waypoint.withScope(serverKey, waypoint.profile()));
            changed = true;
        }
        return changed;
    }

    private ServerWaypoints readServerWaypoints(Path file) throws IOException {
        WaypointFile.Contents contents;
        try (var source = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            contents = WAYPOINTS.read(source);
        }
        List<Waypoint> loaded = contents.waypoints();
        int schema = contents.schema();
        boolean legacy = schema < WaypointStyleMigration.WAYPOINT_SCHEMA;
        if (legacy) {
            try {
                WaypointStyleMigration.apply(presetsFile, loaded);
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("Could not migrate the waypoint styles in {}; leaving the file unchanged", file, exception);
                return new ServerWaypoints(loaded, true, false);
            }
        }
        return new ServerWaypoints(loaded, legacy, true);
    }

    private record ServerWaypoints(List<Waypoint> waypoints, boolean legacy, boolean writable) { }

    private void saveWaypoints() {
        waypointRevision++;
        saves.save(loadedWaypointFile, loadedServerKey, waypoints);
    }

    private boolean saveWaypointsNow() {
        waypointRevision++;
        return persistWaypoints(loadedWaypointFile, loadedServerKey, waypoints);
    }

    private boolean persistWaypoints(Path file, String serverKey, List<Waypoint> values) {
        return saves.save(file, serverKey, values).join();
    }

    private static boolean writeServerWaypoints(Path file, List<Waypoint> values) {
        return write(file, target -> WAYPOINTS.write(target, values));
    }

    private void saveMetadata() {
        if (!metadataWritable) return;
        if (profilesSavePending) {
            metadataSavePending = true;
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", CURRENT_SCHEMA_VERSION);
        if (playerSnapshot != null) {
            JsonObject player = new JsonObject();
            player.addProperty("X", playerSnapshot.x());
            player.addProperty("Y", playerSnapshot.y());
            player.addProperty("Z", playerSnapshot.z());
            root.add("Player", player);
        }
        if (!legacyWaypoints.isEmpty()) {
            root.add("waypoints", GSON.toJsonTree(legacyWaypoints, WAYPOINT_LIST));
        }
        metadataSavePending = !write(waypointFile, GSON.toJson(root));
    }

    private boolean saveProfiles() {
        if (!profilesWritable) return false;
        profilesSavePending = !write(profilesFile, GSON.toJson(profiles));
        return !profilesSavePending;
    }

    private ServerProfiles profileState(String serverKey) {
        String key = normalizeServerKey(serverKey);
        ServerProfiles existing = profiles.get(key);
        if (existing != null) return existing;
        migrateLegacySingleplayerProfile(key);
        return profiles.computeIfAbsent(key, ignored -> new ServerProfiles());
    }

    private void migrateLegacySingleplayerProfile(String key) {
        if (!key.startsWith("singleplayer:") || !key.equals(ServerScope.current())) return;
        String[] legacyKeys = {"singleplayer:.", ServerScope.legacySingleplayer()};
        for (String legacyKey : legacyKeys) {
            if (legacyKey == null || legacyKey.equals(key)) continue;
            ServerProfiles legacy = profiles.remove(legacyKey);
            if (legacy != null) {
                profiles.put(key, legacy);
                saveProfiles();
                return;
            }
        }
    }

    private void normalizeProfiles() {
        for (ServerProfiles state : profiles.values()) normalizeProfile(state);
    }

    private static void normalizeProfile(ServerProfiles state) {
        if (state.schemaVersion <= 0) state.schemaVersion = CURRENT_SCHEMA_VERSION;
        if (state.names == null) state.names = new ArrayList<>();
        state.names.removeIf(name -> name == null || name.isBlank());
        if (state.names.isEmpty()) state.names.add("Default");
        state.activeIndex = Math.max(0, Math.min(state.activeIndex, state.names.size() - 1));
    }

    private Path resolveServerFile(String fileName) {
        if (fileName == null || !fileName.matches("[a-z0-9]{16}\\.json")) return null;
        Path resolved = waypointDirectory.resolve(fileName).normalize();
        return waypointDirectory.equals(resolved.getParent()) ? resolved : null;
    }

    private String newServerFileName() {
        for (int attempt = 0; attempt < 1000; attempt++) {
            StringBuilder name = new StringBuilder(21);
            for (int i = 0; i < 16; i++) name.append(FILE_CHARS[RANDOM.nextInt(FILE_CHARS.length)]);
            name.append(".json");
            String candidate = name.toString();
            boolean assigned = profiles.values().stream().anyMatch(state -> candidate.equals(state.file));
            if (!assigned && !Files.exists(waypointDirectory.resolve(candidate))) return candidate;
        }
        throw new IllegalStateException("Could not allocate waypoint file");
    }

    private static String normalizeServerKey(String serverKey) {
        return serverKey == null || serverKey.isBlank() ? "unknown" : serverKey;
    }

    private static final class ServerProfiles {
        int schemaVersion = CURRENT_SCHEMA_VERSION;
        List<String> names = new ArrayList<>(List.of("Default"));
        int activeIndex;
        String file;
    }

    private static PlayerSnapshot readPlayerSnapshot(JsonElement element) {
        if (element == null || !element.isJsonObject()) return null;
        try {
            JsonObject player = element.getAsJsonObject();
            return new PlayerSnapshot(player.get("X").getAsInt(), player.get("Y").getAsInt(), player.get("Z").getAsInt());
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private record PlayerSnapshot(int x, int y, int z) { }

    void retryPendingWrites(boolean inWorld) {
        long now = System.nanoTime();
        if (lastPersistenceRetry != 0 && now - lastPersistenceRetry < 1_000_000_000L) return;
        lastPersistenceRetry = now;
        if (settingsSavePending && settingsWritable) saveSettings();
        if (languages != null) languages.retryPendingSave();
        if (languageSavePending && settingsWritable) saveLanguage();
        if (recentIconsSavePending) saveRecentIcons();
        retryMetadata();
        saves.retry();
        if (inWorld && !legacyWaypoints.isEmpty() && profilesWritable && metadataWritable
                && !profilesSavePending && !metadataSavePending) claimLegacy(ServerScope.current());
    }

    private void retryMetadata() {
        if (profilesSavePending && profilesWritable) saveProfiles();
        if (metadataSavePending && metadataWritable && !profilesSavePending) saveMetadata();
    }

    boolean flushPendingData() {
        retryMetadata();
        return saves.flush() && !profilesSavePending && !metadataSavePending;
    }

    void close() {
        if (settingsSavePending) saveSettings();
        if (languages != null) languages.retryPendingSave();
        if (languageSavePending) saveLanguage();
        if (recentIconsSavePending) saveRecentIcons();
        retryMetadata();
        saves.close();
    }

    private static void requireSupportedSchema(JsonObject object) throws IOException {
        if (!object.has("schemaVersion")) return;
        try {
            int version = object.get("schemaVersion").getAsInt();
            if (version > CURRENT_SCHEMA_VERSION) throw new IOException("Unsupported data schema");
        } catch (RuntimeException exception) {
            throw new IOException("Invalid data schema", exception);
        }
    }

    private String readJson(Path file) throws IOException {
        String json = Files.readString(file);
        rememberJson(file, json);
        return json;
    }

    private boolean write(Path file, String json) {
        if (json.equals(savedJson.get(file)) && Files.isRegularFile(file)) return true;
        if (!write(file, target -> target.write(json))) return false;
        rememberJson(file, json);
        return true;
    }

    private void rememberJson(Path file, String json) {
        if (json.length() <= 256 * 1024) savedJson.put(file, json);
        else savedJson.remove(file);
    }

    private interface Content {
        void write(Writer target) throws IOException;
    }

    private static boolean write(Path file, Content content) {
        Path temporary = null;
        try {
            Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try (Writer target = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                content.write(target);
            }
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            synchronized (REPORTED_WRITE_FAILURES) {
                REPORTED_WRITE_FAILURES.remove(file);
            }
            return true;
        } catch (IOException | RuntimeException exception) {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignoredAgain) { }
            }
            synchronized (REPORTED_WRITE_FAILURES) {
                if (REPORTED_WRITE_FAILURES.add(file)) {
                    LOGGER.error("Could not save Waypoints Plus data to {}", file, exception);
                }
            }
            return false;
        }
    }
}
