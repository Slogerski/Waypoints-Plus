package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import pl.slogerski.waypointsplus.core.Waypoint;
import pl.slogerski.waypointsplus.core.WaypointDimensionFilter;
import pl.slogerski.waypointsplus.core.WaypointListLayout;
import pl.slogerski.waypointsplus.core.WaypointListFilter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class WaypointManagerScreen extends ScaledScreen {
    private final WaypointListLayout list = new WaypointListLayout();
    private final List<Row> rows = new ArrayList<>();
    private final Screen parent;
    private final Selection selection;
    private List<Waypoint> profileEntries = List.of();
    private List<Waypoint> entries = List.of();
    private EditBox search;
    private Button exportButton, selectAllButton, deleteSelectedButton;
    private List<String> dimensionFilters = List.of(WaypointDimensionFilter.ALL);
    private String profileName = "Default";

    WaypointManagerScreen(Screen parent) { this(parent, new Selection()); }
    private WaypointManagerScreen(Screen parent, Selection selection) {
        super(Component.literal("Waypoints Plus"));
        this.parent = parent;
        this.selection = selection;
    }

    @Override protected void init() {
        clearRows();
        String scope = ServerScope.current();
        WaypointConfigStore store = WaypointsPlusClient.config();
        store.refreshLanguage();
        List<String> profiles = store.profiles(scope);
        int profileIndex = store.activeProfileIndex(scope);
        profileName = profiles.get(profileIndex);
        profileEntries = store.waypoints().stream()
                .filter(w -> scope.equals(w.serverKey()) && profileName.equals(w.profile())).toList();
        dimensionFilters = WaypointDimensionFilter.available(
                profileEntries.stream().map(Waypoint::dimension).toList());
        if (!dimensionFilters.contains(selection.dimensionFilter)) {
            selection.dimensionFilter = WaypointDimensionFilter.ALL;
        }
        entries = WaypointListFilter.filter(profileEntries, selection.dimensionFilter, selection.query);
        selection.ids.retainAll(new java.util.HashSet<>(entries.stream().map(Waypoint::id).toList()));
        list.configure(height, entries.size());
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
        exportButton = addRenderableWidget(Button.builder(Component.literal(UiText.get("Export ↑", "Eksportuj ↑")), b -> exportSelected())
                .pos(width / 2 + 114, 25).size(68, 20).build());
        exportButton.active = !selection.ids.isEmpty();
        selectAllButton = addRenderableWidget(Button.builder(Component.empty(), b -> toggleAll())
                .pos(left, 48).size(20, 20).build());
        selectAllButton.active = !entries.isEmpty();
        String deleteLabel = selection.confirmDelete
                ? UiText.get("Confirm Delete", "Potwierdź usunięcie")
                : UiText.get("Delete Selected", "Usuń zaznaczone");
        deleteSelectedButton = addRenderableWidget(Button.builder(Component.literal(deleteLabel), b -> deleteSelected())
                .pos(left + 239, 48).size(123, 20).build());
        deleteSelectedButton.active = !selection.ids.isEmpty();
        resizeRows(left);
        setScroll(selection.scrollOffset);
        int navY = list.footerY();
        search = new EditBox(font, left + 90, navY + 6, 65, 10,
                Component.literal(UiText.get("Filter waypoints", "Filtruj waypointy")));
        search.setBordered(false);
        search.setMaxLength(128);
        search.setValue(selection.query);
        addRenderableWidget(search);
        Button dimensionButton = addRenderableWidget(Button.builder(Component.literal(dimensionFilterLabel()), b -> cycleDimensionFilter())
                .pos(left, navY).size(79, 20).build());
        dimensionButton.active = dimensionFilters.size() > 1;
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Settings", "Ustawienia")),
                b -> openSettings()).pos(left + 166, navY).size(130, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiText.get("Done", "Gotowe")), b -> onClose())
                .pos(left + 302, navY).size(60, 20).build());
        search.setResponder(this::filter);
    }

    private void toggle(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        if (!selection.ids.add(waypoint.id())) selection.ids.remove(waypoint.id());
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void teleportWaypoint(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        WaypointTeleport.teleport(minecraft, waypoint);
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
        selection.scrollOffset = 0;
        selection.ids.clear();
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private String dimensionFilterLabel() {
        return selection.dimensionFilter.isEmpty()
                ? UiText.get("All", "Wszystkie")
                : WaypointDimensionFilter.label(selection.dimensionFilter);
    }

    private void toggleAll() {
        boolean allSelected = !entries.isEmpty() && selection.ids.size() == entries.size();
        selection.confirmSingleDelete = null;
        if (allSelected) selection.ids.clear();
        else entries.forEach(waypoint -> selection.ids.add(waypoint.id()));
        selection.confirmDelete = false;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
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
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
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
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void resolveImport(String scope, WaypointPresetTransfer.Payload imported) {
        if (!imported.missingPresets().isEmpty()) {
            minecraft.gui.setScreen(new ImportPresetScreen(this, imported, values -> finishImport(scope, values)));
        } else finishImport(scope, imported.remapPresets(java.util.Map.of()));
    }

    private void finishImport(String scope, WaypointPresetTransfer.Payload imported) {
        if (minecraft.level == null || !scope.equals(ServerScope.current())) {
            selection.message = UiText.get("Import cancelled: world or server changed", "Import anulowany: zmieniono świat lub serwer");
            minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
            return;
        }
        WaypointConfigStore.ImportResult result = WaypointsPlusClient.config().importWaypoints(scope, profileName, imported);
        selection.message = result.saved()
                ? UiText.get("Imported ", "Zaimportowano ") + WaypointCountText.format(result.added())
                : UiText.get("Could not save imported waypoints", "Nie udało się zapisać importowanych waypointów");
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void deleteSelected() {
        selection.confirmSingleDelete = null;
        if (!selection.confirmDelete) {
            selection.confirmDelete = true;
            minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
            return;
        }
        int removed = selection.ids.size();
        WaypointsPlusClient.config().removeWaypoints(Set.copyOf(selection.ids));
        selection.ids.clear();
        selection.confirmDelete = false;
        selection.message = UiText.get("Deleted ", "Usunięto ") + WaypointCountText.format(removed);
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void deleteWaypoint(Waypoint waypoint) {
        if (!waypoint.id().equals(selection.confirmSingleDelete)) {
            selection.confirmSingleDelete = waypoint.id();
            selection.confirmDelete = false;
            minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
            return;
        }
        WaypointsPlusClient.config().removeWaypoint(waypoint.id());
        selection.ids.remove(waypoint.id());
        selection.confirmSingleDelete = null;
        minecraft.gui.setScreen(new WaypointManagerScreen(parent, selection));
    }

    @Override protected void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        drawFilter(graphics);
        showRows(false);
        super.extractContent(graphics, mouseX, mouseY, delta);
        showRows(true);
        graphics.centeredText(font, title, width / 2, 8, 0xFFFFFFFF);
        graphics.centeredText(font,
                Component.literal(UiText.get("Profile: ", "Profil: ") + profileName), width / 2, 31, 0xFFD946EF);
        int left = width / 2 - 180;
        graphics.text(font, selection.ids.size() == entries.size() && !entries.isEmpty() ? "☑" : "☐", left + 4, 54, 0xFFACACAC, true);
        graphics.text(font, WaypointCountText.format(entries.size()), left + 26, 54, 0xFF555555, true);
        if (!selection.message.isEmpty()) {
            graphics.centeredText(font, Component.literal(selection.message), width / 2, list.bottom(), 0xFFBBBBBB);
        }
        graphics.enableScissor(0, WaypointListLayout.TOP, width, list.bottom());
        int rowMouseY = list.containsY(mouseY) ? mouseY : -1;
        for (Row row : rows) {
            if (row.waypoint == null || !list.visible(row.index)) continue;
            for (Button button : row.buttons) {
                if (GuiAccess.visible(button)) GuiAccess.draw(button, graphics, mouseX, rowMouseY, delta);
            }
            Waypoint w = row.waypoint;
            int y = row.y + 6;
            String rowDimension = w.dimension();
            String dimensionLabel = WaypointDimensionFilter.label(rowDimension);
            float labelScale = 0.75f;
            float labelX = left - 6 - font.width(dimensionLabel) * labelScale;
            graphics.pose().pushMatrix();
            graphics.pose().translate(labelX, y + 1);
            graphics.pose().scale(labelScale, labelScale);
            graphics.text(font, dimensionLabel, 0, 0, WaypointDimensionFilter.labelColor(rowDimension), true);
            graphics.pose().popMatrix();
            graphics.text(font, selection.ids.contains(w.id()) ? "☑" : "☐", left + 4, y, 0xFFACACAC, true);
            if (w.id().equals(selection.confirmSingleDelete)) {
                graphics.text(font, UiText.get("Sure?", "Na pewno?"), list.confirmationX(width / 2 - 181), y, 0xFFFFA0A0, true);
            }
            String line = WaypointsPlusClient.config().settings().showCoordinates
                    ? w.name() + "  [" + w.x() + ", " + w.y() + ", " + w.z() + "]"
                    : w.name();
            int iconX = left + (row.canTeleport ? 218 : 257);
            if (row.icon != null) row.icon.drawIcon(graphics, iconX, y - 4);
            graphics.text(font, row.icon == null ? line : font.plainSubstrByWidth(line, iconX - left - 26 - 4), left + 26, y, parseColor(w.colorArgb()), true);
        }
        graphics.disableScissor();
        drawScrollbar(graphics, mouseX, mouseY);
    }

    private void filter(String query) {
        if (selection.query.equals(query)) return;
        selection.query = query;
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        entries = WaypointListFilter.filter(profileEntries, selection.dimensionFilter, query);
        selection.ids.retainAll(new HashSet<>(entries.stream().map(Waypoint::id).toList()));
        selectAllButton.active = !entries.isEmpty();
        exportButton.active = deleteSelectedButton.active = !selection.ids.isEmpty();
        deleteSelectedButton.setMessage(Component.literal(UiText.get("Delete Selected", "Usuń zaznaczone")));
        list.configure(height, entries.size());
        resizeRows(width / 2 - 181);
        setScroll(0);
    }

    private void resizeRows(int left) {
        while (rows.size() > list.slotCount()) {
            Row row = rows.remove(rows.size() - 1);
            for (Button button : row.buttons) {
                if (getFocused() == button) setFocused(null);
                removeWidget(button);
            }
            row.closeIcon();
        }
        while (rows.size() < list.slotCount()) rows.add(new Row(left));
    }

    private void drawFilter(GuiGraphicsExtractor graphics) {
        int x = width / 2 - 181 + 85;
        GuiPalette.textInput(graphics, x, list.footerY(), 75, 20);
        if (selection.query.isEmpty() && !search.isFocused()) {
            graphics.text(font, UiText.get("Filter", "Filtruj"), x + 5, list.footerY() + 6, 0xFF999999, false);
        }
    }

    private void setScroll(double offset) {
        list.scrollTo(offset);
        updateRows();
    }

    private void updateRows() {
        int first = list.firstIndex();
        if (!rows.isEmpty()) Collections.rotate(rows, rows.get(0).index - first);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            row.index = first + i;
            row.bind(row.index < entries.size() ? entries.get(row.index) : null);
            row.y = list.rowY(row.index);
            for (Button button : row.buttons) {
                button.setY(row.y);
                if (!list.visible(row.index) && getFocused() == button) setFocused(null);
            }
        }
        selection.scrollOffset = list.offset();
        showRows(true);
    }

    private void showRows(boolean visible) {
        for (Row row : rows) row.show(visible && list.visible(row.index));
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!list.scrollable()) return;
        int x = list.scrollbarX(width / 2 - 181);
        graphics.fill(x, WaypointListLayout.TOP, x + WaypointListLayout.SCROLLBAR_WIDTH, list.bottom(), 0xFF000000);
        int top = list.thumbTop(), bottom = top + list.thumbHeight();
        int color = mouseX >= x && mouseX < x + WaypointListLayout.SCROLLBAR_WIDTH && mouseY >= top && mouseY < bottom
                ? 0xFFADADB6 : 0xFF85858C;
        graphics.fill(x + 1, top, x + 3, bottom, color);
        if (bottom - top > 2) graphics.fill(x, top + 1, x + 4, bottom - 1, color);
    }

    @Override protected boolean scrollContent(double x, double y, double horizontal, double vertical) {
        if (list.scrollable() && list.containsY(y) && x >= 0 && x < width) {
            setScroll(list.offset() - vertical * WaypointListLayout.ROW_HEIGHT);
            return true;
        }
        return super.scrollContent(x, y, horizontal, vertical);
    }

    @Override protected boolean clickContent(double x, double y, int button) {
        if (button == 0 && list.pressScrollbar(x, y, width / 2 - 181)) {
            updateRows();
            return true;
        }
        if (!list.containsY(y)) {
            showRows(false);
            try {
                return super.clickContent(x, y, button);
            } finally {
                showRows(true);
            }
        }
        return super.clickContent(x, y, button);
    }

    @Override protected boolean dragContent(double x, double y, int button, double dx, double dy) {
        if (button == 0 && list.dragScrollbar(y)) {
            updateRows();
            return true;
        }
        return super.dragContent(x, y, button, dx, dy);
    }

    @Override protected boolean releaseContent(double x, double y, int button) {
        if (button == 0 && list.releaseScrollbar()) return true;
        return super.releaseContent(x, y, button);
    }

    private final class Row {
        final Button[] buttons;
        Waypoint waypoint;
        WaypointPresetPreview icon;
        boolean canTeleport;
        int index, y;

        Row(int left) {
            Button select = addRenderableWidget(Button.builder(Component.empty(), b -> {
                if (waypoint != null) toggle(waypoint);
            }).pos(left, 0).size(20, 20).build());
            Button teleport = addRenderableWidget(Button.builder(Component.literal("/tp"), b -> {
                if (waypoint != null) teleportWaypoint(waypoint);
            }).pos(left + 239, 0).size(33, 20).build());
            Button edit = addRenderableWidget(Button.builder(Component.literal(UiText.get("Edit", "Edytuj")), b -> {
                if (waypoint != null) editWaypoint(waypoint);
            }).pos(left + 278, 0).size(58, 20).build());
            Button delete = addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
                if (waypoint != null) deleteWaypoint(waypoint);
            }).pos(left + 342, 0).size(20, 20).build());
            buttons = new Button[] {select, teleport, edit, delete};
        }

        void bind(Waypoint value) {
            if (waypoint == value) return;
            for (Button button : buttons) if (getFocused() == button) setFocused(null);
            closeIcon();
            waypoint = value;
            canTeleport = value != null && WaypointTeleport.available(minecraft, value);
            if (value == null) return;
            WaypointPreset preset = WaypointPresetStore.find(value.presetId());
            if (preset == null || !preset.icon) return;
            if (!preset.pngIcon && !value.iconId().isEmpty()) preset.item = value.iconId();
            icon = new WaypointPresetPreview(preset, font);
        }

        void show(boolean visible) {
            visible &= waypoint != null;
            for (Button button : buttons) GuiAccess.setVisible(button, visible);
            GuiAccess.setVisible(buttons[1], visible && canTeleport);
        }

        void closeIcon() {
            if (icon != null) icon.close();
            icon = null;
        }
    }

    private static int parseColor(String value) {
        try { return (int)Long.parseLong(value.replace("#", ""), 16); }
        catch (RuntimeException ignored) { return 0xFFFFFFFF; }
    }

    @Override public void onClose() { Minecraft.getInstance().gui.setScreen(parent); }

    private void clearRows() {
        for (Row row : rows) row.closeIcon();
        rows.clear();
    }

    @Override public void removed() {
        clearRows();
        super.removed();
    }

    private static final class Selection {
        final Set<java.util.UUID> ids = new HashSet<>();
        double scrollOffset;
        String query = "";
        String dimensionFilter = WaypointDimensionFilter.ALL;
        String message = "";
        boolean confirmDelete;
        java.util.UUID confirmSingleDelete;
    }
}
