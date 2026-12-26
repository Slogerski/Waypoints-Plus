package pl.slogerski.waypointsplus.fabric;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

final class RecoveryPrompt {
    record Option(String label, int y, BooleanSupplier select) { }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private final DataBackups.Problem problem;
    private boolean confirming;
    private boolean failed;

    RecoveryPrompt(DataBackups.Problem problem) {
        this.problem = problem;
    }

    static String title(DataBackups.Problem problem) {
        if (problem.issue() != null) return UiText.get("WaypointsPlus: Storage error", "WaypointsPlus: Błąd danych");
        return problem.needsUpdate()
                ? UiText.get("Update WaypointsPlus", "Zaktualizuj WaypointsPlus")
                : UiText.get("WaypointsPlus: Could not load data", "WaypointsPlus: Błąd wczytywania danych");
    }

    String fileName() {
        return problem.server() == null ? problem.file().getFileName().toString() : problem.server();
    }

    private String timestamp(DataBackups.Copy copy) {
        String count = copy.count() > 0 ? " (" + copy.count() + ")" : "";
        return DATE.format(Instant.ofEpochMilli(copy.timestamp())) + count;
    }

    int height() {
        return problem.needsUpdate() ? 190 : 150;
    }

    boolean warning() {
        return failed || confirming;
    }

    List<String> lines() {
        if (problem.issue() != null) {
            return switch (problem.issue()) {
                case CONFLICT -> List.of(UiText.get("Another instance changed this file.", "Plik został zmieniony poza grą."),
                        UiText.get("Local changes saved in recovery/. Reload data.", "Zmiany zapisano w recovery/. Wczytaj dane ponownie."));
                case FOLDER -> List.of(UiText.get("Waypoint folder unavailable. Saving blocked.", "Folder waypointów niedostępny. Zapis zablokowany."));
                case AMBIGUOUS -> List.of(UiText.get("Multiple matching folders. Saving blocked.", "Kilka pasujących folderów. Zapis zablokowany."));
                case MIGRATION -> List.of(UiText.get("Migration failed. Original data kept.", "Błąd migracji. Zachowano oryginalne dane."));
                case BACKUP -> List.of(UiText.get("Could not save a backup. Check the log.", "Nie udało się utworzyć kopii. Sprawdź log."));
                case WRITE -> List.of(UiText.get("Save failed. Check disk space and permissions.", "Błąd zapisu. Sprawdź miejsce na dysku i uprawnienia."));
            };
        }
        if (failed) return List.of(UiText.get("Action failed. Check the log.", "Operacja nie powiodła się. Sprawdź log."));
        if (!problem.needsUpdate()) {
            return List.of(problem.copies().isEmpty()
                    ? UiText.get("No usable backup. Saving blocked.", "Brak poprawnej kopii. Zapis zablokowany.")
                    : UiText.get("Choose a backup. The original will be kept.", "Wybierz kopię. Oryginał zostanie zachowany."));
        }
        boolean waypoints = problem.server() != null || fileName().equals("profiles.json") || fileName().equals("waypoints.json");
        if (confirming) {
            String source = problem.copies().isEmpty()
                    ? (waypoints ? UiText.get("No compatible backup. Start with an empty file?", "Brak zgodnej kopii. Utworzyć pusty zapis?")
                    : UiText.get("No compatible backup. Use defaults?", "Brak zgodnej kopii. Użyć ustawień domyślnych?"))
                    : UiText.get("Restore backup: ", "Przywrócić kopię: ") + timestamp(problem.copies().get(0)) + "?";
            return List.of(source,
                    waypoints ? UiText.get("All your waypoints may disappear from the game.", "Wszystkie waypointy mogą zniknąć z gry.")
                            : UiText.get("You may lose all changes in this file.", "Możesz stracić wszystkie zmiany w tym pliku."),
                    UiText.get("The newer file will be kept in recovery/.", "Nowszy plik zachowamy w folderze recovery/."),
                    UiText.get("Updating the mod is safer.", "Bezpieczniej jest zaktualizować moda."));
        }
        SchemaVersion schema = problem.newer();
        return List.of(UiText.get("File format: ", "Format pliku: ") + schema.found()
                        + UiText.get("   Supported: ", "   Obsługiwany: ") + schema.supported(),
                UiText.get("Update the mod to read this file.", "Zaktualizuj moda, aby odczytać ten plik."),
                UiText.get("Cancel keeps this file unchanged and read-only.", "Anuluj: plik pozostanie bez zmian i bez zapisu."),
                waypoints ? UiText.get("Unsaved waypoints will be lost on restart.", "Po restarcie stracisz niezapisane waypointy.")
                        : UiText.get("Unsaved changes will be lost on restart.", "Po restarcie stracisz niezapisane zmiany."));
    }

    List<Option> options() {
        var config = WaypointsPlusClient.config();
        List<Option> options = new ArrayList<>();
        if (!problem.needsUpdate()) {
            for (var copy : problem.copies()) {
                options.add(new Option(UiText.get("Restore ", "Przywróć ") + timestamp(copy), 62 + options.size() * 24,
                        () -> done(config.restore(problem, copy))));
            }
        } else if (confirming) {
            options.add(new Option(UiText.get("I understand. Continue", "Rozumiem, kontynuuj"), 129,
                    () -> done(config.downgrade(problem))));
        } else {
            options.add(new Option(UiText.get("Restore older data", "Przywróć starszą wersję danych"), 103, () -> {
                confirming = true;
                failed = false;
                return false;
            }));
            options.add(new Option(UiText.get("Don't show again for this format", "Nie wyświetlaj więcej dla tego formatu"), 129,
                    () -> done(config.backups.mute(problem))));
        }
        options.add(new Option(UiText.get("Cancel", "Anuluj"), height() - 34, () -> true));
        return options;
    }

    private boolean done(boolean success) {
        failed = !success;
        if (failed) confirming = false;
        return success;
    }
}
