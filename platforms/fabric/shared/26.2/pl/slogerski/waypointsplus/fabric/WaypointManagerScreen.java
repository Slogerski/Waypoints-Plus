package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.slogerski.waypointsplus.core.Waypoint;
import pl.slogerski.waypointsplus.core.WaypointDimensionFilter;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class WaypointManagerScreen extends WaypointScreen {
    private static final int PAGE_SIZE = 6;
    private final WaypointPresetPreview[] rowIcons = new WaypointPresetPreview[PAGE_SIZE];
    private final int[] rowIconX = new int[PAGE_SIZE];
    private final Screen parent;
    private final int requestedPage;
    private final Selection selection;
    private List<Waypoint> entries = List.of();
    private List<String> dimensionFilters = List.of(WaypointDimensionFilter.ALL);
    private int page;
    private String profileName = "Default";

    WaypointManagerScreen(Screen parent) { this(parent, 0, new Selection()); }
    private WaypointManagerScreen(Screen parent, int page, Selection selection) {
        super(Component.literal("Waypoints Plus"));
        this.parent = parent;
        this.requestedPage = page;
        this.selection = selection;
    }

    @Override protected void init() {
        clearRowIcons();
        String scope = ServerScope.current();
        WaypointConfigStore store = WaypointsPlusClient.config();
        store.refreshLanguage();
        List<String> profiles = store.profiles(scope);
        int profileIndex = store.activeProfileIndex(scope);
        profileName = profiles.get(profileIndex);
        List<Waypoint> profileEntries = store.waypoints().stream()
                .filter(w -> scope.equals(w.serverKey()) && profileName.equals(w.profile())).toList();
        dimensionFilters = WaypointDimensionFilter.available(
                profileEntries.stream().map(Waypoint::dimension).toList());
        if (!dimensionFilters.contains(selection.dimensionFilter)) {
            selection.dimensionFilter = WaypointDimensionFilter.ALL;
        }
        entries = profileEntries.stream()
                .filter(w -> WaypointDimensionFilter.matches(selection.dimensionFilter, w.dimension())).toList();
        selection.ids.retainAll(new java.util.HashSet<>(entries.stream().map(Waypoint::id).toList()));
        int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(requestedPage, pages - 1));
        int left = width / 2 - 181;
        addRenderableWidget(Button.builder(Component.literal(UiText.get("↓ Import", "↓ Importuj")), b -> importClipboard(scope))
                .pos(width / 2 - 181, 25).size(68, 20).build());
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            store.selectProfile(scope, profileIndex - 1);
            minecraft.gui.setScreen(new WaypointManagerScreen(parent));
        }).pos(width / 2 - 105, 25).size(28, 20).build()).active = profileIndex > 0;
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            store.selectProfile(scope, profileIndex + 1);
            minecraft.gui.setScreen(new WaypointManagerScreen(parent));
        }).pos(width / 2 + 77, 25).size(28, 20).build()).active = profileIndex + 1 < profiles.size();
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Export ↑", "Eksportuj ↑")), b -> exportSelected())
                .pos(width / 2 + 114, 25).size(68, 20).build()).active = !selection.ids.isEmpty();
        boolean allSelected = !entries.isEmpty() && selection.ids.size() == entries.size();
        addRenderableWidget(Button.builder(Component.empty(), b -> toggleAll(allSelected))
                .pos(left, 48).size(20, 20).build()).active = !entries.isEmpty();
        String deleteLabel = selection.confirmDelete
                ? UiText.get("Confirm Delete", "Potwierdź usunięcie")
                : UiText.get("Delete Selected", "Usuń zaznaczone");
        addRenderableWidget(Button.builder(Component.literal(deleteLabel), b -> deleteSelected())
                .pos(left + 239, 48).size(123, 20).build()).active = !selection.ids.isEmpty();
        int y = 73, from = page * PAGE_SIZE;
        for (int i = from; i < Math.min(entries.size(), from + PAGE_SIZE); i++) {
            Waypoint waypoint = entries.get(i);
            int rowY = y + (i - from) * 25;
            addRenderableWidget(Button.builder(Component.empty(),
                    b -> toggle(waypoint)).pos(left, rowY).size(20, 20).build());
            boolean canTeleport = WaypointTeleport.available(minecraft, waypoint);
            WaypointPreset preset = WaypointPresetStore.find(waypoint.presetId());
            if (preset != null && preset.icon) {
                if (!preset.pngIcon && !waypoint.iconId().isEmpty()) preset.item = waypoint.iconId();
                rowIcons[i - from] = new WaypointPresetPreview(preset, font);
                rowIconX[i - from] = left + (canTeleport ? 239 : 278) - 20;
            }
            if (canTeleport) {
                addRenderableWidget(Button.builder(Component.literal("/tp"),
                        b -> teleportWaypoint(waypoint))
                        .pos(left + 239, rowY).size(33, 20).build());
            }
            addRenderableWidget(Button.builder(Component.literal(UiText.get("Edit", "Edytuj")),
                    b -> editWaypoint(waypoint))
                    .pos(left + 278, rowY).size(58, 20).build());
            addRenderableWidget(Button.builder(Component.literal("✕"), b -> deleteWaypoint(waypoint))
                    .pos(left + 342, rowY).size(20, 20).build());
        }
        int navY = y + PAGE_SIZE * 25 + 6;
        Button previous = Button.builder(Component.literal("<"), b -> changePage(page - 1))
                .pos(left, navY).size(36, 20).build(); previous.active = page > 0; addRenderableWidget(previous);
        Button next = Button.builder(Component.literal(">"), b -> changePage(page + 1))
                .pos(left + 43, navY).size(36, 20).build(); next.active = page + 1 < pages; addRenderableWidget(next);
        addRenderableWidget(Button.builder(Component.literal(dimensionFilterLabel()), b -> cycleDimensionFilter())
                .pos(left + 85, navY).size(75, 20).build()).active = dimensionFilters.size() > 1;
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Settings", "Ustawienia")),
                b -> openSettings()).pos(left + 166, navY).size(130, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Done", "Gotowe")), b -> onClose())
                .pos(left + 302, navY).size(60, 20).build());
    }

    private void toggle(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        if (!selection.ids.add(waypoint.id())) selection.ids.remove(waypoint.id());
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
    }

    private void teleportWaypoint(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        WaypointTeleport.teleport(minecraft, waypoint);
    }

    private void changePage(int targetPage) {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, targetPage, selection));
    }

    private void editWaypoint(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new EditWaypointScreen(this, waypoint));
    }

    private void openSettings() {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointSettingsScreen(this));
    }

    private void cycleDimensionFilter() {
        selection.dimensionFilter = WaypointDimensionFilter.next(selection.dimensionFilter, dimensionFilters);
        selection.ids.clear();
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, 0, selection));
    }

    private String dimensionFilterLabel() {
        return selection.dimensionFilter.isEmpty()
                ? UiText.get("All", "Wszystkie")
                : WaypointDimensionFilter.label(selection.dimensionFilter);
    }

    private void toggleAll(boolean allSelected) {
        selection.confirmSingleDelete = null;
        if (allSelected) selection.ids.clear();
        else entries.forEach(waypoint -> selection.ids.add(waypoint.id()));
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
    }

    private void exportSelected() {
        selection.confirmSingleDelete = null;
        List<Waypoint> selected = entries.stream().filter(w -> selection.ids.contains(w.id())).toList();
        if (selected.isEmpty()) return;
        try {
            minecraft.keyboardHandler.setClipboard(WaypointPresetTransfer.exportText(selected));
            selection.message = UiText.get("Copied ", "Skopiowano ") + WaypointCountText.format(selected.size());
        } catch (RuntimeException exception) {
            selection.message = UiText.get("Could not export waypoint data", "Nie udało się wyeksportować waypointów");
        }
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
    }

    private void importClipboard(String scope) {
        selection.confirmSingleDelete = null;
        try {
            WaypointPresetTransfer.Payload imported = WaypointPresetTransfer.importText(minecraft.keyboardHandler.getClipboard());
            if (!WaypointTransfer.customDimensions(imported.entries()).isEmpty()) {
                minecraft.gui.setScreen(new ImportDimensionWarningScreen(this, imported.entries(),
                        minecraft.level.dimension().identifier().toString(),
                        values -> resolveImport(scope, imported.withEntries(values))));
                return;
            }
            resolveImport(scope, imported);
            return;
        } catch (RuntimeException exception) {
            selection.message = UiText.get("Invalid waypoint data in clipboard", "Nieprawidłowe dane w schowku");
        }
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
    }

    private void resolveImport(String scope, WaypointPresetTransfer.Payload imported) {
        if (!imported.missingPresets().isEmpty()) {
            minecraft.gui.setScreen(new ImportPresetScreen(this, imported, values -> finishImport(scope, values)));
        } else finishImport(scope, imported.remapPresets(java.util.Map.of()));
    }

    private void finishImport(String scope, WaypointPresetTransfer.Payload imported) {
        if (minecraft.level == null || !scope.equals(ServerScope.current())) {
            selection.message = UiText.get("Import cancelled: world or server changed", "Import anulowany: zmieniono świat lub serwer");
            minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
            return;
        }
        WaypointConfigStore.ImportResult result = WaypointsPlusClient.config().importWaypoints(scope, profileName, imported);
        selection.message = result.saved()
                ? UiText.get("Imported ", "Zaimportowano ") + WaypointCountText.format(result.added())
                : UiText.get("Could not save imported waypoints", "Nie udało się zapisać importowanych waypointów");
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
    }

    private void deleteSelected() {
        selection.confirmSingleDelete = null;
        if (!selection.confirmDelete) {
            selection.confirmDelete = true;
            minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
            return;
        }
        int removed = selection.ids.size();
        WaypointsPlusClient.config().removeWaypoints(Set.copyOf(selection.ids));
        selection.ids.clear();
        selection.confirmDelete = false;
        selection.message = UiText.get("Deleted ", "Usunięto ") + WaypointCountText.format(removed);
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
    }

    private void deleteWaypoint(Waypoint waypoint) {
        if (!waypoint.id().equals(selection.confirmSingleDelete)) {
            selection.confirmSingleDelete = waypoint.id();
            selection.confirmDelete = false;
            minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
            return;
        }
        WaypointsPlusClient.config().removeWaypoint(waypoint.id());
        selection.ids.remove(waypoint.id());
        selection.confirmSingleDelete = null;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, page, selection));
    }

    @Override public void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.drawScreen(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal(UiText.get("Profile: ", "Profil: ") + profileName), width / 2, 31, 0xFFD946EF);
        int left = width / 2 - 180;
        graphics.text(font, selection.ids.size() == entries.size() && !entries.isEmpty() ? "☑" : "☐",
                left + 4, 54, 0xFFACACAC, true);
        graphics.text(font, WaypointCountText.format(entries.size()), left + 26, 54, 0xFF555555, true);
        if (!selection.message.isEmpty()) {
            graphics.centeredText(font, Component.literal(selection.message), width / 2, 218, 0xFFBBBBBB);
        }
        int from = page * PAGE_SIZE;
        for (int i = from; i < Math.min(entries.size(), from + PAGE_SIZE); i++) {
            Waypoint w = entries.get(i);
            String rowDimension = w.dimension();
            String dimensionLabel = WaypointDimensionFilter.label(rowDimension);
            float labelScale = 0.75f;
            float labelX = left - 6 - font.width(dimensionLabel) * labelScale;
            graphics.pose().pushMatrix();
            graphics.pose().translate(labelX, 80 + (i - from) * 25);
            graphics.pose().scale(labelScale, labelScale);
            graphics.text(font, dimensionLabel, 0, 0,
                    WaypointDimensionFilter.labelColor(rowDimension), true);
            graphics.pose().popMatrix();
            graphics.text(font, selection.ids.contains(w.id()) ? "☑" : "☐",
                    left + 4, 79 + (i - from) * 25, 0xFFACACAC, true);
            if (w.id().equals(selection.confirmSingleDelete)) {
                graphics.text(font, UiText.get("Sure?", "Na pewno?"),
                        left + 365, 79 + (i - from) * 25, 0xFFFFA0A0, true);
            }
            String line = WaypointsPlusClient.config().settings().showCoordinates
                    ? w.name() + "  [" + w.x() + ", " + w.y() + ", " + w.z() + "]"
                    : w.name();
            WaypointPresetPreview icon = rowIcons[i - from];
            int iconX = rowIconX[i - from];
            if (icon != null) icon.drawIcon(graphics, iconX, 75 + (i - from) * 25);
            graphics.text(font, icon == null ? line : font.plainSubstrByWidth(line, iconX - left - 26 - 4),
                    left + 26, 79 + (i - from) * 25, parseColor(w.colorArgb()), true);
        }
    }

    private static int parseColor(String value) {
        try { return (int)Long.parseLong(value.replace("#", ""), 16); }
        catch (RuntimeException ignored) { return 0xFFFFFFFF; }
    }

    @Override public void drawBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (pl.slogerski.waypointsplus.core.UiRenderBudget.shouldRenderBlur(this, width, height,
                WaypointsPlusClient.config().settings().menuBackground)) {
            super.drawBackground(graphics, mouseX, mouseY, delta);
        }
    }

    @Override public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }

    private void clearRowIcons() {
        for (int i = 0; i < rowIcons.length; i++) {
            if (rowIcons[i] != null) rowIcons[i].close();
            rowIcons[i] = null;
        }
    }

    @Override public void removed() {
        clearRowIcons();
        super.removed();
    }

    private static final class Selection {
        final Set<java.util.UUID> ids = new HashSet<>();
        String dimensionFilter = WaypointDimensionFilter.ALL;
        String message = "";
        boolean confirmDelete;
        java.util.UUID confirmSingleDelete;
    }
}
