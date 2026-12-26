package pl.slogerski.waypointsplus.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import pl.slogerski.waypointsplus.core.Waypoint;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
    private final Path directory;
    private final Path waypointDirectory;
    private final Path waypointFile;
    private final Path settingsFile;
    private final Path profilesFile;
    private final Path presetsFile;
    private final Path recentIconsFile;
    private final boolean ogulniegaPresent;
    private List<String> recentIconIds;
    private final WaypointSaveQueue saves;
    private Set<String> ambiguousServers = Set.of();
    final DataBackups backups;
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

    WaypointConfigStore() {
        this(FabricLoader.getInstance().getConfigDir().resolve("waypointsplus"),
                FabricLoader.getInstance().isModLoaded("ogulniega-mod"));
    }

    WaypointConfigStore(Path directory, boolean ogulniegaPresent) {
        this.directory = directory;
        backups = new DataBackups(directory);
        saves = new WaypointSaveQueue(this::writeServerWaypoints, backups.writes::conflicted);
        this.ogulniegaPresent = ogulniegaPresent;
        waypointDirectory = directory.resolve("waypoints");
        waypointFile = directory.resolve("waypoints.json");
        settingsFile = directory.resolve("settings.json");
        profilesFile = directory.resolve("profiles.json");
        presetsFile = directory.resolve("presets.json");
        recentIconsFile = directory.resolve("recent-icons.json");
    }

    List<Waypoint> waypoints() {
        return waypoints(ServerScope.current());
    }

    List<Waypoint> waypoints(String serverKey) {
        ensureServerLoaded(serverKey);
        return waypoints;
    }

    WaypointSettings settings() { return settings; }

    boolean savePresets(String json) {
        return backups.save(presetsFile, json.getBytes(StandardCharsets.UTF_8), StoredPresets::check);
    }

    boolean restore(DataBackups.Problem problem, DataBackups.Copy copy) {
        if (problem.needsUpdate()) return false;
        return recover(problem, copy);
    }

    boolean downgrade(DataBackups.Problem problem) {
        if (!problem.needsUpdate()) return false;
        return recover(problem, null);
    }

    private boolean recover(DataBackups.Problem problem, DataBackups.Copy copy) {
        if (problem.issue() != null || !drainWrites()) return false;
        try {
            Path file = problem.file();
            if (problem.needsUpdate()) {
                byte[] defaults = problem.copies().isEmpty() ? compatibleDefaults(problem) : null;
                backups.writes.locked(() -> DataBackups.downgrade(problem, defaults));
            } else {
                backups.writes.locked(() -> DataBackups.restore(problem, copy));
            }
            if (file.equals(presetsFile) && !WaypointPresetStore.reload()) return false;
            boolean language = file.equals(directory.resolve("language.json"));
            if (file.equals(settingsFile) || language) languages = null;
            load();
            if (language) return languages.writable();
            if (file.equals(settingsFile)) return settingsWritable;
            if (file.equals(profilesFile)) return profilesWritable && !profilesSavePending && ambiguousServers.isEmpty()
                    && (loadedServerKey == null || waypointWritable);
            if (file.equals(waypointFile)) return metadataWritable;
            return problem.server() == null || !problem.server().equals(loadedServerKey)
                    || waypointWritable && (file.equals(loadedWaypointFile) || WaypointFolders.isLegacyFile(file.getFileName().toString()));
        } catch (IOException | RuntimeException error) {
            if (problem.needsUpdate()) backups.report(problem.file(), problem.server(), problem.validator(), error);
            LOGGER.warn("Could not restore {}", problem.file(), error);
            return false;
        }
    }

    private byte[] compatibleDefaults(DataBackups.Problem problem) throws IOException {
        Path file = problem.file();
        if (problem.server() != null) {
            var json = new java.io.StringWriter();
            WAYPOINTS.write(json, List.of());
            return json.toString().getBytes(StandardCharsets.UTF_8);
        }
        if (file.equals(settingsFile)) return GSON.toJson(new WaypointSettings()).getBytes(StandardCharsets.UTF_8);
        if (file.equals(profilesFile)) return "{}".getBytes(StandardCharsets.UTF_8);
        if (file.equals(presetsFile)) {
            var defaults = new StoredPresets(WaypointStyleMigration.PRESET_SCHEMA, List.of(), Map.of());
            return GSON.toJson(defaults).getBytes(StandardCharsets.UTF_8);
        }
        if (file.equals(directory.resolve("language.json"))) return languages.data();
        if (!file.equals(waypointFile)) throw new IOException("Unknown data file");
        JsonObject empty = new JsonObject();
        empty.addProperty("schemaVersion", SchemaVersion.METADATA);
        return GSON.toJson(empty).getBytes(StandardCharsets.UTF_8);
    }

    void toggleGrouping() {
        settings.smartWaypoints = !settings.smartWaypoints;
        saveSettings();
    }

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
                    new OgulniegaLanguage(ogulniegaPresent), backups);
        }
        settings.language = languages.language();
    }

    private void saveLanguage() {
        if (!settingsWritable) return;
        languageSavePending = true;
        try {
            JsonObject saved = JsonParser.parseString(readJson(settingsFile)).getAsJsonObject();
            saved.addProperty("language", settings.language);
            languageSavePending = !write(settingsFile, GSON.toJson(saved));
            if (backups.writes.conflicted(settingsFile)) {
                languageSavePending = false;
                settingsWritable = false;
            }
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
        if (!saveProfiles()) {
            state.names.set(index, oldName);
            return;
        }
        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint waypoint = waypoints.get(i);
            if (oldName.equals(waypoint.profile())) {
                waypoints.set(i, waypoint.withScope(waypoint.serverKey(), clean));
            }
        }
        saveWaypointsNow();
    }

    void removeProfile(String serverKey, String name) {
        ensureServerLoaded(serverKey);
        if (!waypointWritable || !profilesWritable) return;
        if ("Default".equals(name)) return;
        ServerProfiles state = profileState(serverKey);
        int index = state.names.indexOf(name);
        if (index < 0 || !protectWaypoints()) return;
        int previous = state.activeIndex;
        state.names.remove(index);
        if (state.activeIndex > index) state.activeIndex--;
        else if (state.activeIndex == index) state.activeIndex = Math.max(0, index - 1);
        normalizeProfile(state);
        if (!saveProfiles()) {
            state.names.add(index, name);
            state.activeIndex = previous;
            return;
        }
        waypoints.removeIf(waypoint -> name.equals(waypoint.profile()));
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
        if (!ids.isEmpty() && protectWaypoints() && waypoints.removeIf(waypoint -> ids.contains(waypoint.id()))) saveWaypoints();
    }

    private boolean protectWaypoints() {
        if (!saves.flush() || backups.writes.conflicted(loadedWaypointFile)) return false;
        Path file = loadedWaypointFile;
        String key = loadedServerKey;
        try {
            backups.writes.locked(() -> {
                byte[] data = DataBackups.read(file);
                if (!decode(data).waypoints().equals(waypoints)) throw new IOException("Waypoints changed on disk");
                DataBackups.Validator validator = bytes -> BackupValidation.waypoints(bytes, key);
                DataBackups.saved(file, data, validator, validator.check(data));
            });
            return true;
        } catch (IOException | RuntimeException error) {
            backups.warn(file, key, DataBackups.Issue.BACKUP, error);
            return false;
        }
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
        if (!drainWrites()) return;
        if (languages != null && backups.writes.conflicted(directory.resolve("language.json"))) languages = null;
        ambiguousServers = Set.of();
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
            try {
                loadSettings();
            } catch (IOException | RuntimeException error) {
                backups.report(settingsFile, null, BackupValidation::settings, error);
                settings = new WaypointSettings();
                settingsWritable = false;
            }
            try {
                loadProfiles();
            } catch (IOException | RuntimeException error) {
                backups.report(profilesFile, null, BackupValidation::profiles, error);
                profiles = new LinkedHashMap<>();
                profilesWritable = false;
            }
            List<Waypoint> oldWaypoints;
            try {
                oldWaypoints = readMetadata();
            } catch (IOException | RuntimeException error) {
                backups.report(waypointFile, null, BackupValidation::metadata, error);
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
        } catch (IOException | RuntimeException error) {
            backups.warn(waypointDirectory, null, DataBackups.Issue.FOLDER, error);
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
        boolean saved = write(settingsFile, GSON.toJson(settings));
        if (!saved && backups.writes.conflicted(settingsFile)) settingsWritable = false;
        settingsSavePending = !saved && settingsWritable;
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
        if (key.equals(loadedServerKey) && (loadedWaypointFile != null || !waypointWritable)) {
            if (waypointWritable && (!profilesWritable || backups.writes.conflicted(loadedWaypointFile))) waypointWritable = false;
            return;
        }
        if (ambiguousServers.contains(key)) {
            backups.warn(waypointDirectory.resolve("profiles.json"), key, DataBackups.Issue.AMBIGUOUS,
                    new IOException("Multiple matching waypoint folders"));
            bindUnreadableServerFile(key, null);
            return;
        }
        if (!profilesWritable) {
            loadedServerKey = key;
            loadedWaypointFile = null;
            waypoints = new ArrayList<>();
            waypointWritable = false;
            waypointRevision++;
            return;
        }
        ServerProfiles state = profileState(key);
        Path file = null;
        try {
            Files.createDirectories(waypointDirectory);
            if (state.file != null) {
                file = waypointDirectory.resolve(state.file);
                bindUnreadableServerFile(key, file);
                byte[] data = DataBackups.read(file);
                serverValidator(key).check(data);
                waypoints = decode(data).waypoints();
                backups.warn(file, key, DataBackups.Issue.MIGRATION, new IOException("Legacy file is read-only"));
                return;
            }
            if (state.folder == null) {
                createFreshServerFile(key);
                return;
            }
            file = WaypointFolders.file(waypointDirectory, state.folder);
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
            ServerWaypoints stored = readServerWaypoints(file, key);
            List<Waypoint> loaded = stored.waypoints();
            boolean rekeyed = rekeyWaypoints(loaded, key);
            loadedServerKey = key;
            loadedWaypointFile = file;
            waypoints = loaded;
            waypointWritable = stored.writable();
            if (waypointWritable) {
                int previousNames = state.names.size();
                Set<String> known = new HashSet<>(state.names);
                for (Waypoint point : loaded) {
                    if (known.add(point.profile())) state.names.add(point.profile());
                }
                if (known.size() != previousNames && !saveProfiles()) waypointWritable = false;
            }
            if (waypointWritable && (rekeyed || stored.legacy())) persistWaypoints(file, key, loaded);
            waypointRevision++;
        } catch (IOException | RuntimeException error) {
            if (file != null) backups.report(file, key, serverValidator(key), error);
            else backups.warn(state.folder == null ? waypointDirectory : waypointDirectory.resolve(state.folder),
                    key, DataBackups.Issue.FOLDER, error);
            bindUnreadableServerFile(key, file);
        }
    }

    private void bindUnreadableServerFile(String serverKey, Path file) {
        loadedServerKey = normalizeServerKey(serverKey);
        loadedWaypointFile = file;
        waypoints = new ArrayList<>();
        waypointWritable = false;
        waypointRevision++;
    }

    private void createFreshServerFile(String key) throws IOException {
        ServerProfiles state = profileState(key);
        String folder = createServerFolder();
        Path file = WaypointFolders.file(waypointDirectory, folder);
        if (!writeServerWaypoints(file, List.of())) throw new IOException("Cannot initialize " + file);
        state.folder = folder;
        if (!saveProfiles()) {
            bindUnreadableServerFile(key, file);
            return;
        }
        loadedServerKey = key;
        loadedWaypointFile = file;
        waypoints = new ArrayList<>();
        waypointWritable = true;
        waypointRevision++;
    }

    private List<Waypoint> readMetadata() throws IOException {
        if (DataBackups.absent(waypointFile)) {
            backups.absentFile(waypointFile);
            return new ArrayList<>();
        }
        byte[] data = DataBackups.read(waypointFile);
        int count = BackupValidation.metadata(data);
        JsonElement root = JsonParser.parseString(remember(waypointFile, data));
        JsonElement entries = root;
        if (!root.isJsonArray()) {
            JsonObject object = root.getAsJsonObject();
            playerSnapshot = readPlayerSnapshot(object.get("Player"));
            if (!object.has("waypoints")) {
                backups.accepted(waypointFile, data, BackupValidation::metadata, count, false);
                return new ArrayList<>();
            }
            entries = object.get("waypoints");
        }
        List<Waypoint> loaded = GSON.fromJson(entries, WAYPOINT_LIST);
        if (loaded == null) return new ArrayList<>();
        WaypointStyleMigration.apply(presetsFile, loaded);
        backups.accepted(waypointFile, data, BackupValidation::metadata, count, true);
        return loaded;
    }

    private void loadSettings() throws IOException {
        if (DataBackups.absent(settingsFile)) {
            backups.absentFile(settingsFile);
            return;
        }
        byte[] data = DataBackups.read(settingsFile);
        int count = BackupValidation.settings(data);
        JsonElement json = JsonParser.parseString(remember(settingsFile, data));
        WaypointSettings loaded = GSON.fromJson(json, WaypointSettings.class);
        if (loaded != null) {
            settings = loaded;
            backups.accepted(settingsFile, data, BackupValidation::settings, count, false);
            JsonElement language = json.getAsJsonObject().get("language");
            savedLanguage = language != null && language.isJsonPrimitive() && language.getAsJsonPrimitive().isString()
                    && ("en".equals(language.getAsString()) || "pl".equals(language.getAsString()));
        }
    }

    private void loadProfiles() throws IOException {
        if (DataBackups.absent(profilesFile)) {
            backups.absentFile(profilesFile);
            profiles = new LinkedHashMap<>();
            JsonObject recovered = new JsonObject();
            ambiguousServers = WaypointProfileRecovery.restoreMissingFileLinks(waypointDirectory, recovered);
            if (recovered.size() > 0) loadProfileLinks(recovered, null);
            return;
        }
        byte[] data = DataBackups.read(profilesFile);
        JsonObject source = BackupValidation.readProfiles(data);
        boolean legacy = WaypointFolders.needsMigration(source);
        backups.accepted(profilesFile, data, BackupValidation::profiles, source.size(), legacy);
        remember(profilesFile, data);
        ambiguousServers = WaypointProfileRecovery.restoreMissingFileLinks(waypointDirectory, source);
        loadProfileLinks(source, data);
    }

    private void loadProfileLinks(JsonObject source, byte[] data) throws IOException {
        Type type = new TypeToken<Map<String, ServerProfiles>>() { }.getType();
        boolean migrate = data != null && WaypointFolders.needsMigration(source);
        List<WaypointFolders.Copy> copies = migrate ? WaypointFolders.prepare(waypointDirectory, source) : List.of();
        Map<String, ServerProfiles> loaded = GSON.fromJson(source, type);
        if (migrate) {
            String json = GSON.toJson(loaded);
            if (!json.equals(savedJson.get(profilesFile))) {
                byte[] updated = json.getBytes(StandardCharsets.UTF_8);
                backups.writes.locked(() -> {
                    WaypointFolders.commit(profilesFile, data, updated, copies);
                    String digest = DataBackups.hash(updated);
                    backups.writes.loaded(profilesFile, digest);
                    backups.committed(profilesFile, updated, BackupValidation::profiles, loaded.size(), digest);
                });
                rememberJson(profilesFile, json);
            }
        }
        profiles = new LinkedHashMap<>(loaded);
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
            if (state.file != null) {
                legacyWaypoints.addAll(entry.getValue());
                continue;
            }
            Path file;
            String previousFolder = state.folder;
            try {
                if (state.folder == null) state.folder = createServerFolder();
                file = WaypointFolders.file(waypointDirectory, state.folder);
            } catch (IOException | RuntimeException error) {
                state.folder = previousFolder;
                legacyWaypoints.addAll(entry.getValue());
                continue;
            }
            if (previousFolder != null) {
                try {
                    ServerWaypoints stored = readServerWaypoints(file, key);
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
            Set<UUID> ids = new HashSet<>();
            for (Waypoint waypoint : merged) ids.add(waypoint.id());
            for (Waypoint waypoint : entry.getValue()) {
                if (ids.add(waypoint.id())) merged.add(waypoint);
                if (!state.names.contains(waypoint.profile())) state.names.add(waypoint.profile());
            }
            if (!writeServerWaypoints(file, merged)) {
                state.folder = previousFolder;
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

    private static WaypointFile.Contents decode(byte[] data) throws IOException {
        return WAYPOINTS.read(new InputStreamReader(new ByteArrayInputStream(data), StandardCharsets.UTF_8));
    }

    private static DataBackups.Validator serverValidator(String key) {
        String legacy = key.startsWith("singleplayer:") && key.equals(ServerScope.current())
                ? ServerScope.legacySingleplayer() : null;
        return bytes -> BackupValidation.waypoints(bytes, key, legacy);
    }

    private ServerWaypoints readServerWaypoints(Path file, String key) throws IOException {
        byte[] data = DataBackups.read(file);
        DataBackups.Validator validator = serverValidator(key);
        int count = validator.check(data);
        WaypointFile.Contents contents = decode(data);
        List<Waypoint> loaded = contents.waypoints();
        int schema = contents.schema();
        boolean legacy = schema < WaypointStyleMigration.WAYPOINT_SCHEMA;
        if (legacy) {
            try {
                WaypointStyleMigration.apply(presetsFile, loaded);
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("Could not migrate the waypoint styles in {}; leaving the file unchanged", file, exception);
                backups.warn(file, key, DataBackups.Issue.MIGRATION, exception);
                return new ServerWaypoints(loaded, true, false);
            }
        }
        backups.accepted(file, data, validator, count, legacy);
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

    private boolean writeServerWaypoints(Path file, List<Waypoint> values) {
        String scope = values.isEmpty() ? null : values.get(0).serverKey();
        String key = scope != null && scope.startsWith("singleplayer:") ? null : scope;
        try {
            var json = new java.io.StringWriter();
            WAYPOINTS.write(json, values);
            return backups.save(file, json.toString().getBytes(StandardCharsets.UTF_8),
                    bytes -> BackupValidation.waypoints(bytes, key));
        } catch (IOException | RuntimeException error) {
            backups.warn(file, scope, DataBackups.Issue.WRITE, error);
            return false;
        }
    }

    private void saveMetadata() {
        if (!metadataWritable) return;
        if (profilesSavePending) {
            metadataSavePending = true;
            return;
        }
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", SchemaVersion.METADATA);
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
        boolean saved = write(waypointFile, GSON.toJson(root));
        if (!saved && backups.writes.conflicted(waypointFile)) metadataWritable = false;
        metadataSavePending = !saved && metadataWritable;
    }

    private boolean saveProfiles() {
        if (!profilesWritable) return false;
        boolean saved = write(profilesFile, GSON.toJson(profiles));
        if (!saved && backups.writes.conflicted(profilesFile)) {
            profilesWritable = false;
            metadataWritable = false;
            metadataSavePending = false;
        }
        profilesSavePending = !saved && profilesWritable;
        return saved;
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
        if (state.schemaVersion <= 0) state.schemaVersion = state.file == null ? WaypointFolders.SCHEMA : 1;
        if (state.names == null) state.names = new ArrayList<>();
        state.names.removeIf(name -> name == null || name.isBlank());
        if (state.names.isEmpty()) state.names.add("Default");
        state.activeIndex = Math.max(0, Math.min(state.activeIndex, state.names.size() - 1));
    }

    private String createServerFolder() throws IOException {
        for (int attempt = 0; attempt < 1000; attempt++) {
            StringBuilder name = new StringBuilder(16);
            for (int i = 0; i < 16; i++) name.append(FILE_CHARS[RANDOM.nextInt(FILE_CHARS.length)]);
            String candidate = name.toString();
            String legacy = candidate + ".json";
            boolean assigned = profiles.values().stream().anyMatch(state -> candidate.equals(state.folder) || legacy.equals(state.file));
            Path old = waypointDirectory.resolve(legacy);
            if (assigned || !Files.notExists(old) || DataBackups.hasBackup(old)) continue;
            try {
                Files.createDirectory(waypointDirectory.resolve(candidate));
                return candidate;
            } catch (java.nio.file.FileAlreadyExistsException ignored) { }
        }
        throw new IOException("Could not allocate waypoint folder");
    }

    private static String normalizeServerKey(String serverKey) {
        return serverKey == null || serverKey.isBlank() ? "unknown" : serverKey;
    }

    private static final class ServerProfiles {
        int schemaVersion = WaypointFolders.SCHEMA;
        List<String> names = new ArrayList<>(List.of("Default"));
        int activeIndex;
        String folder;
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
        saves.retry(now);
        if (backups.retryDue(now)) saves.retryBackups(backups);
        if (inWorld && !legacyWaypoints.isEmpty() && profilesWritable && metadataWritable
                && !profilesSavePending && !metadataSavePending) claimLegacy(ServerScope.current());
    }

    private void retryMetadata() {
        if (profilesSavePending && profilesWritable) saveProfiles();
        if (metadataSavePending && metadataWritable && !profilesSavePending) saveMetadata();
    }

    boolean flushPendingData() {
        boolean saved = drainWrites();
        return backups.retry(true) && saved && !backups.writes.hasConflicts();
    }

    private boolean drainWrites() {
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
        if (!backups.retry(true)) LOGGER.warn("Some backups could not be updated before shutdown.");
    }

    private String readJson(Path file) throws IOException {
        byte[] data = DataBackups.read(file);
        BackupValidation.settings(data);
        return remember(file, data);
    }

    private String remember(Path file, byte[] data) {
        String json = new String(data, StandardCharsets.UTF_8);
        rememberJson(file, json);
        return json;
    }

    private boolean write(Path file, String json) {
        if (json.equals(savedJson.get(file)) && Files.isRegularFile(file)) return true;
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        if (file.equals(recentIconsFile)) {
            try {
                DataBackups.replace(file, data);
            } catch (IOException | RuntimeException error) {
                backups.warn(file, null, DataBackups.Issue.WRITE, error);
                return false;
            }
        } else {
            DataBackups.Validator validator = file.equals(settingsFile) ? BackupValidation::settings
                    : file.equals(profilesFile) ? BackupValidation::profiles : BackupValidation::metadata;
            if (!backups.save(file, data, validator)) {
                savedJson.remove(file);
                return false;
            }
        }
        rememberJson(file, json);
        return true;
    }

    private void rememberJson(Path file, String json) {
        if (json.length() <= 256 * 1024) savedJson.put(file, json);
        else savedJson.remove(file);
    }
}
