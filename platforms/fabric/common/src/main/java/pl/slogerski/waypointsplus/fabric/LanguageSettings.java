package pl.slogerski.waypointsplus.fabric;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class LanguageSettings {
    private static final long RETRY_INTERVAL = 250_000_000L;
    private static final long STARTUP_TIMEOUT = 10_000_000_000L;
    private final Path file;
    private final DataBackups backups;
    private final OgulniegaLanguage api;
    private String mode;
    private String lastLanguage;
    private String ogulniegaLanguage;
    private boolean writable = true;
    private boolean savePending;
    private boolean saveReported;
    private boolean startupComplete;
    private boolean startupStarted;
    private long startupTime;
    private long lastAttempt;

    LanguageSettings(Path file, String legacyLanguage, boolean savedLanguage, OgulniegaLanguage api) {
        this(file, legacyLanguage, savedLanguage, api, null);
    }

    LanguageSettings(Path file, String legacyLanguage, boolean savedLanguage, OgulniegaLanguage api, DataBackups backups) {
        this.file = file;
        this.backups = backups;
        this.api = api;
        lastLanguage = "pl".equals(legacyLanguage) ? "pl_pl" : "en_us";
        mode = !savedLanguage && api.isPresent() ? "ogulniega" : lastLanguage;
        startupComplete = !api.isPresent();
        try {
            if (DataBackups.absent(file)) {
                if (backups != null) backups.absentFile(file);
                save();
            } else {
                if (Files.size(file) > 4096) throw new IOException("Language settings exceed size limit");
                byte[] data = DataBackups.read(file);
                JsonObject object = validate(data);
                if (backups != null) backups.accepted(file, data, LanguageSettings::check, -1, false);
                mode = string(object, "mode");
                lastLanguage = string(object, "lastLanguage");
            }
        } catch (IOException | RuntimeException exception) {
            writable = false;
            mode = lastLanguage;
            if (backups != null) backups.report(file, null, LanguageSettings::check, exception);
        }
    }

    String mode() { return mode; }
    boolean writable() { return writable; }
    String language() { return "pl_pl".equals(lastLanguage) ? "pl" : "en"; }
    boolean isOgulniegaPresent() { return api.isPresent(); }
    boolean isStartupComplete() { return startupComplete; }

    void retryPendingSave() {
        if (savePending) save();
    }

    void cycle() {
        mode = switch (mode) {
            case "pl_pl" -> "en_us";
            case "en_us" -> api.isPresent() ? "ogulniega" : "pl_pl";
            default -> "pl_pl";
        };
        applyMode();
        save();
    }

    void reset() {
        mode = api.isPresent() ? "ogulniega" : "en_us";
        applyMode();
        save();
    }

    private void applyMode() {
        if (!"ogulniega".equals(mode)) lastLanguage = mode;
        else if (ogulniegaLanguage != null) lastLanguage = ogulniegaLanguage;
    }

    boolean readAtStartup(long now) {
        if (startupComplete) return false;
        if (!startupStarted) {
            startupStarted = true;
            startupTime = now;
        } else {
            if (now - startupTime >= STARTUP_TIMEOUT) {
                startupComplete = true;
                return false;
            }
            if (now - lastAttempt < RETRY_INTERVAL) return false;
        }
        lastAttempt = now;
        OgulniegaLanguage.Result result = api.read();
        if (result == OgulniegaLanguage.Result.NOT_READY) return false;
        startupComplete = true;
        return applyResult(result);
    }

    boolean refreshOnOpen() {
        if (!api.isPresent()) return false;
        OgulniegaLanguage.Result result = api.read();
        if (result != OgulniegaLanguage.Result.NOT_READY) startupComplete = true;
        return applyResult(result);
    }

    private boolean applyResult(OgulniegaLanguage.Result result) {
        if (result == OgulniegaLanguage.Result.NOT_READY) return false;
        if (result == OgulniegaLanguage.Result.UNAVAILABLE) return false;
        ogulniegaLanguage = result == OgulniegaLanguage.Result.POLISH ? "pl_pl" : "en_us";
        if (!"ogulniega".equals(mode)) return false;
        boolean changed = !lastLanguage.equals(ogulniegaLanguage);
        lastLanguage = ogulniegaLanguage;
        if (changed) save();
        return changed;
    }

    private static int check(byte[] data) throws IOException {
        validate(data);
        return -1;
    }

    private static JsonObject validate(byte[] data) throws IOException {
        if (data.length > 4096) throw new IOException("Language settings exceed size limit");
        JsonObject object = BackupValidation.parse(data).getAsJsonObject();
        if (!object.has("schemaVersion") || !object.get("schemaVersion").isJsonPrimitive()
                || !object.get("schemaVersion").getAsJsonPrimitive().isNumber()
                || !Integer.toString(SchemaVersion.LANGUAGE).equals(object.get("schemaVersion").getAsString())) {
            throw new IOException("Unsupported language settings schema");
        }
        String savedMode = string(object, "mode");
        String savedLanguage = string(object, "lastLanguage");
        if ((!"ogulniega".equals(savedMode) && !localLanguage(savedMode)) || !localLanguage(savedLanguage)
                || (!"ogulniega".equals(savedMode) && !savedMode.equals(savedLanguage))) {
            throw new IOException("Invalid language settings");
        }
        return object;
    }

    private static String string(JsonObject object, String key) throws IOException {
        if (!object.has(key) || !object.get(key).isJsonPrimitive()
                || !object.get(key).getAsJsonPrimitive().isString()) throw new IOException("Missing language value");
        return object.get(key).getAsString();
    }

    private static boolean localLanguage(String value) {
        return "pl_pl".equals(value) || "en_us".equals(value);
    }

    byte[] data() {
        JsonObject object = new JsonObject();
        object.addProperty("schemaVersion", SchemaVersion.LANGUAGE);
        object.addProperty("mode", mode);
        object.addProperty("lastLanguage", lastLanguage);
        return object.toString().getBytes(StandardCharsets.UTF_8);
    }

    private void save() {
        if (!writable) return;
        savePending = true;
        if (backups != null) {
            savePending = !backups.save(file, data(), LanguageSettings::check);
            if (backups.writes.conflicted(file)) writable = false;
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            DataBackups.replace(file, data());
            savePending = false;
            saveReported = false;
        } catch (IOException | RuntimeException exception) {
            if (!saveReported) {
                saveReported = true;
                org.slf4j.LoggerFactory.getLogger("Waypoints Plus").warn("Could not save language settings", exception);
            }
        }
    }
}
