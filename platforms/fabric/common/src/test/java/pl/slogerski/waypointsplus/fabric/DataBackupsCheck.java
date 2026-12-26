package pl.slogerski.waypointsplus.fabric;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

final class DataBackupsCheck {
    private DataBackupsCheck() { }

    static void run(String json) throws IOException {
        Path dir = Files.createTempDirectory("waypointsplus-recovery-");
        try {
            Path file = dir.resolve("test.json");
            Path latest = dir.resolve("test.json.backup");
            Path old = dir.resolve("test.json.backup.old");
            var backups = new DataBackups(dir);
            DataBackups.Validator check = data -> BackupValidation.waypoints(data, "test");
            byte[] first = json.getBytes(StandardCharsets.UTF_8);
            byte[] second = json.replace("Home", "Farm").getBytes(StandardCharsets.UTF_8);
            Path repeated = dir.resolve("repeated.json");
            int[] checks = {0};
            DataBackups.Validator counted = bytes -> {
                checks[0]++;
                return check.check(bytes);
            };
            require(backups.save(repeated, first, counted));
            require(backups.save(repeated, second, counted));
            require(backups.save(repeated, first, counted));
            require(checks[0] == 3);
            var before = Files.getLastModifiedTime(repeated);
            require(backups.save(repeated, first.clone(), counted));
            require(checks[0] == 3 && before.equals(Files.getLastModifiedTime(repeated)));
            Files.write(repeated, second);
            require(!backups.save(repeated, first, counted));
            require(backups.poll().issue() == DataBackups.Issue.CONFLICT);
            require(Arrays.equals(Files.readAllBytes(repeated), second));
            require(DataBackups.absent(file));
            DataBackups.checkpoint(file, first, check, false);
            DataBackups.checkpoint(file, second, check, false);
            require(Arrays.equals(first, Files.readAllBytes(latest)) && Files.notExists(old));
            DataBackups.checkpoint(file, second, check, true);
            DataBackups.checkpoint(file, second, check, true);
            byte[] empty = bytes("{\"schemaVersion\":2,\"waypoints\":[]}");
            reject(() -> DataBackups.checkpoint(file, empty, check, false));
            DataBackups.checkpoint(file, empty, check, true);
            DataBackups.checkpoint(file, empty, check, false);
            for (String invalid : List.of("null", "{}", "{", "[{}]", "[] garbage", json.replace("\"x\"", "\"xx\""),
                    json.replace("\"x\"", "\"x\":4,\"x\""), json.replace("30,", "3.5,"),
                    json.replace("\"test\"", "\"other\""), json.replace("\"schemaVersion\": 2", "\"schemaVersion\": 99"))) {
                reject(() -> DataBackups.checkpoint(file, bytes(invalid), check, true));
                require(Arrays.equals(second, Files.readAllBytes(latest)) && Arrays.equals(first, Files.readAllBytes(old)));
            }
            reject(() -> DataBackups.absent(file));
            var missing = problem(backups, file, check);
            require(missing.copies().size() == 2);
            DataBackups.restore(missing, missing.copies().get(0));
            require(Arrays.equals(second, Files.readAllBytes(file)));
            Files.writeString(file, "broken");
            var damaged = problem(backups, file, check);
            Files.writeString(file, "changed");
            reject(() -> DataBackups.restore(damaged, damaged.copies().get(0)));
            require(Files.readString(file).equals("changed"));
            Files.writeString(file, "broken");
            Files.write(latest, first);
            reject(() -> DataBackups.restore(damaged, damaged.copies().get(0)));
            Files.writeString(latest, json.replace("30,", "31,"));
            require(problem(backups, file, check).copies().size() == 1);
            reject(() -> DataBackups.checkpoint(file, second, check, true));
            require(Arrays.equals(first, Files.readAllBytes(old)));
            Files.writeString(latest, "{");
            reject(() -> DataBackups.checkpoint(file, second, check, true));
            var fallback = problem(backups, file, check);
            require(fallback.copies().size() == 1 && fallback.copies().get(0).path().equals(old));
            DataBackups.restore(fallback, fallback.copies().get(0));
            require(Arrays.equals(first, Files.readAllBytes(latest)));
            require(Arrays.equals(first, Files.readAllBytes(file)) && Arrays.equals(first, Files.readAllBytes(old)));
            DataBackups.checkpoint(file, second, check, true);
            require(Arrays.equals(second, Files.readAllBytes(latest)) && Arrays.equals(first, Files.readAllBytes(old)));
            try (var files = Files.list(dir)) {
                Path archived = files.filter(path -> path.getFileName().toString().startsWith("test.json.corrupted-")).findFirst().orElseThrow();
                require(Files.readString(archived).equals("broken"));
            }
            reject(() -> BackupValidation.settings(bytes("{\"enabled\":true,\"scale\":-1}")));
            reject(() -> BackupValidation.profiles(bytes("{\"x\":{\"names\":[\"Default\"],\"file\":\"../other.json\"}}")));
            reject(() -> BackupValidation.metadata(bytes("{\"Player\":{\"X\":0}}")));
            require(BackupValidation.settings(bytes(new com.google.gson.Gson().toJson(new WaypointSettings()))) == -1);
            require(BackupValidation.profiles(bytes("{\"test\":{\"schemaVersion\":1,\"names\":[\"Default\"],\"activeIndex\":0}}")) == 1);
            require(BackupValidation.metadata(bytes("{\"schemaVersion\":1,\"Player\":{\"X\":1,\"Y\":2,\"Z\":3}}")) == -1);
        } finally {
            try (var files = Files.walk(dir)) {
                for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static DataBackups.Problem problem(DataBackups backups, Path file, DataBackups.Validator check) {
        backups.report(file, "test", check, new IOException("Test"));
        return backups.poll();
    }

    private static byte[] bytes(String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    private interface Operation {
        void run() throws IOException;
    }

    private static void reject(Operation operation) {
        try {
            operation.run();
            throw new AssertionError("Invalid snapshot accepted");
        } catch (IOException | RuntimeException expected) { }
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Backup regression");
    }
}
