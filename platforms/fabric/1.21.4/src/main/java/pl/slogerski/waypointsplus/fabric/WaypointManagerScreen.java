package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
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
    private TextFieldWidget search;
    private ButtonWidget exportButton, selectAllButton, deleteSelectedButton;
    private List<String> dimensionFilters = List.of(WaypointDimensionFilter.ALL);
    private String profileName = "Default";

    WaypointManagerScreen(Screen parent) { this(parent, new Selection()); }
    private WaypointManagerScreen(Screen parent, Selection selection) {
        super(Text.literal("Waypoints Plus"));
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
        int left = width / 2 - 180;

        addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("↓ Import", "↓ Importuj")), b -> importClipboard(scope))
                .dimensions(width / 2 - 181, 25, 68, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> {
            store.selectProfile(scope, profileIndex - 1);
            client.setScreen(new WaypointManagerScreen(parent));
        }).dimensions(width / 2 - 105, 25, 28, 20).build()).active = profileIndex > 0;
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> {
            store.selectProfile(scope, profileIndex + 1);
            client.setScreen(new WaypointManagerScreen(parent));
        }).dimensions(width / 2 + 77, 25, 28, 20).build()).active = profileIndex + 1 < profiles.size();
        exportButton = addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("Export ↑", "Eksportuj ↑")), b -> exportSelected())
                .dimensions(width / 2 + 114, 25, 68, 20).build());
        exportButton.active = !selection.ids.isEmpty();

        selectAllButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> toggleAll())
                .dimensions(left - 1, 48, 20, 20).build());
        selectAllButton.active = !entries.isEmpty();
        String deleteLabel = selection.confirmDelete
                ? UiText.get("Confirm Delete", "Potwierdź usunięcie")
                : UiText.get("Delete Selected", "Usuń zaznaczone");
        deleteSelectedButton = addDrawableChild(ButtonWidget.builder(Text.literal(deleteLabel), b -> deleteSelected())
                .dimensions(left + 239, 48, 123, 20).build());
        deleteSelectedButton.active = !selection.ids.isEmpty();

        resizeRows(left);
        setScroll(selection.scrollOffset);
        int navY = list.footerY();
        search = new TextFieldWidget(textRenderer, left + 90, navY + 6, 65, 10,
                Text.literal(UiText.get("Filter waypoints", "Filtruj waypointy")));
        search.setDrawsBackground(false);
        search.setMaxLength(128);
        search.setText(selection.query);
        addDrawableChild(search);
        ButtonWidget dimensionButton = addDrawableChild(ButtonWidget.builder(Text.literal(dimensionFilterLabel()), b -> cycleDimensionFilter())
                .dimensions(left, navY, 79, 20).build());
        dimensionButton.active = dimensionFilters.size() > 1;
        addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("Settings", "Ustawienia")),
                b -> openSettings()).dimensions(left + 166, navY, 130, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("Done", "Gotowe")), b -> close())
                .dimensions(left + 302, navY, 60, 20).build());
        search.setChangedListener(this::filter);
    }

    private void toggle(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        if (!selection.ids.add(waypoint.id())) selection.ids.remove(waypoint.id());
        selection.confirmDelete = false;
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void teleportWaypoint(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        WaypointTeleport.teleport(client, waypoint);
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void editWaypoint(Waypoint waypoint) {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        client.setScreen(new EditWaypointScreen(this, waypoint));
    }

    private void openSettings() {
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        client.setScreen(new WaypointSettingsScreen(this));
    }

    private void cycleDimensionFilter() {
        selection.dimensionFilter = WaypointDimensionFilter.next(selection.dimensionFilter, dimensionFilters);
        selection.scrollOffset = 0;
        selection.ids.clear();
        selection.confirmSingleDelete = null;
        selection.confirmDelete = false;
        client.setScreen(new WaypointManagerScreen(parent, selection));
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
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void exportSelected() {
        selection.confirmSingleDelete = null;
        List<Waypoint> selected = entries.stream().filter(w -> selection.ids.contains(w.id())).toList();
        if (selected.isEmpty()) return;
        try {
            client.keyboard.setClipboard(WaypointPresetTransfer.exportText(selected));
            selection.message = UiText.get("Copied ", "Skopiowano ") + WaypointCountText.format(selected.size());
        } catch (RuntimeException exception) {
            selection.message = UiText.get("Could not export waypoint data", "Nie udało się wyeksportować waypointów");
        }
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void importClipboard(String scope) {
        selection.confirmSingleDelete = null;
        try {
            WaypointPresetTransfer.Payload imported = WaypointPresetTransfer.importText(client.keyboard.getClipboard());
            if (!WaypointTransfer.customDimensions(imported.entries()).isEmpty()) {
                client.setScreen(new ImportDimensionWarningScreen(this, imported.entries(),
                        client.world.getRegistryKey().getValue().toString(),
                        values -> resolveImport(scope, imported.withEntries(values))));
                return;
            }
            resolveImport(scope, imported);
            return;
        } catch (RuntimeException exception) {
            selection.message = UiText.get("Invalid waypoint data in clipboard", "Nieprawidłowe dane w schowku");
        }
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void resolveImport(String scope, WaypointPresetTransfer.Payload imported) {
        if (!imported.missingPresets().isEmpty()) {
            client.setScreen(new ImportPresetScreen(this, imported, values -> finishImport(scope, values)));
        } else finishImport(scope, imported.remapPresets(java.util.Map.of()));
    }

    private void finishImport(String scope, WaypointPresetTransfer.Payload imported) {
        if (client.world == null || !scope.equals(ServerScope.current())) {
            selection.message = UiText.get("Import cancelled: world or server changed", "Import anulowany: zmieniono świat lub serwer");
            client.setScreen(new WaypointManagerScreen(parent, selection));
            return;
        }
        WaypointConfigStore.ImportResult result = WaypointsPlusClient.config().importWaypoints(scope, profileName, imported);
        selection.message = result.saved()
                ? UiText.get("Imported ", "Zaimportowano ") + WaypointCountText.format(result.added())
                : UiText.get("Could not save imported waypoints", "Nie udało się zapisać importowanych waypointów");
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void deleteSelected() {
        selection.confirmSingleDelete = null;
        if (!selection.confirmDelete) {
            selection.confirmDelete = true;
            client.setScreen(new WaypointManagerScreen(parent, selection));
            return;
        }
        int removed = selection.ids.size();
        WaypointsPlusClient.config().removeWaypoints(Set.copyOf(selection.ids));
        selection.ids.clear();
        selection.confirmDelete = false;
        selection.message = UiText.get("Deleted ", "Usunięto ") + WaypointCountText.format(removed);
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    private void deleteWaypoint(Waypoint waypoint) {
        if (!waypoint.id().equals(selection.confirmSingleDelete)) {
            selection.confirmSingleDelete = waypoint.id();
            selection.confirmDelete = false;
            client.setScreen(new WaypointManagerScreen(parent, selection));
            return;
        }
        WaypointsPlusClient.config().removeWaypoint(waypoint.id());
        selection.ids.remove(waypoint.id());
        selection.confirmSingleDelete = null;
        client.setScreen(new WaypointManagerScreen(parent, selection));
    }

    @Override protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        drawFilter(context);
        showRows(false);
        super.renderContent(context, mouseX, mouseY, delta);
        showRows(true);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 8, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.literal(UiText.get("Profile: ", "Profil: ") + profileName), width / 2, 31, 0xFFD946EF);
        int left = width / 2 - 180;
        context.drawTextWithShadow(textRenderer, selection.ids.size() == entries.size() && !entries.isEmpty() ? "☑" : "☐", left + 4, 54, 0xFFACACAC);
        context.drawTextWithShadow(textRenderer, WaypointCountText.format(entries.size()), left + 26, 54, 0xFF555555);
        if (!selection.message.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal(selection.message), width / 2, list.bottom(), 0xFFBBBBBB);
        }
        context.enableScissor(0, WaypointListLayout.TOP, width, list.bottom());
        int rowMouseY = list.containsY(mouseY) ? mouseY : -1;
        for (Row row : rows) {
            if (row.waypoint == null || !list.visible(row.index)) continue;
            for (ButtonWidget button : row.buttons) {
                if (button.visible) button.render(context, mouseX, rowMouseY, delta);
            }
            Waypoint w = row.waypoint;
            int y = row.y + 6;
            String rowDimension = w.dimension();
            String dimensionLabel = WaypointDimensionFilter.label(rowDimension);
            float labelScale = 0.75f;
            float labelX = left - 6 - textRenderer.getWidth(dimensionLabel) * labelScale;
            context.getMatrices().push();
            context.getMatrices().translate(labelX, y + 1, 0);
            context.getMatrices().scale(labelScale, labelScale, 1.0f);
            context.drawTextWithShadow(textRenderer, dimensionLabel, 0, 0, WaypointDimensionFilter.labelColor(rowDimension));
            context.getMatrices().pop();
            context.drawTextWithShadow(textRenderer, selection.ids.contains(w.id()) ? "☑" : "☐", left + 4, y, 0xFFACACAC);
            if (w.id().equals(selection.confirmSingleDelete)) {
                context.drawTextWithShadow(textRenderer, UiText.get("Sure?", "Na pewno?"), list.confirmationX(width / 2 - 180), y, 0xFFFFA0A0);
            }
            String line = WaypointsPlusClient.config().settings().showCoordinates
                    ? w.name() + "  [" + w.x() + ", " + w.y() + ", " + w.z() + "]"
                    : w.name();
            int iconX = left + (row.canTeleport ? 218 : 257);
            if (row.icon != null) row.icon.drawIcon(context, iconX, y - 4);
            context.drawTextWithShadow(textRenderer, row.icon == null ? line : textRenderer.trimToWidth(line, iconX - left - 26 - 4), left + 26, y, parseColor(w.colorArgb()));
        }
        context.disableScissor();
        drawScrollbar(context, mouseX, mouseY);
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
        deleteSelectedButton.setMessage(Text.literal(UiText.get("Delete Selected", "Usuń zaznaczone")));
        list.configure(height, entries.size());
        resizeRows(width / 2 - 180);
        setScroll(0);
    }

    private void resizeRows(int left) {
        while (rows.size() > list.slotCount()) {
            Row row = rows.remove(rows.size() - 1);
            for (ButtonWidget button : row.buttons) {
                if (getFocused() == button) setFocused(null);
                remove(button);
            }
            row.closeIcon();
        }
        while (rows.size() < list.slotCount()) rows.add(new Row(left));
    }

    private void drawFilter(DrawContext context) {
        int x = width / 2 - 180 + 85;
        GuiPalette.textInput(context, x, list.footerY(), 75, 20);
        if (selection.query.isEmpty() && !search.isFocused()) {
            context.drawTextWithShadow(textRenderer, UiText.get("Filter", "Filtruj"), x + 5, list.footerY() + 6, 0xFF999999);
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
            for (ButtonWidget button : row.buttons) {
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

    private void drawScrollbar(DrawContext context, int mouseX, int mouseY) {
        if (!list.scrollable()) return;
        int x = list.scrollbarX(width / 2 - 180);
        context.fill(x, WaypointListLayout.TOP, x + WaypointListLayout.SCROLLBAR_WIDTH, list.bottom(), 0xFF000000);
        int top = list.thumbTop(), bottom = top + list.thumbHeight();
        int color = mouseX >= x && mouseX < x + WaypointListLayout.SCROLLBAR_WIDTH && mouseY >= top && mouseY < bottom
                ? 0xFFADADB6 : 0xFF85858C;
        context.fill(x + 1, top, x + 3, bottom, color);
        if (bottom - top > 2) context.fill(x, top + 1, x + 4, bottom - 1, color);
    }

    @Override protected boolean scrollContent(double x, double y, double horizontal, double vertical) {
        if (list.scrollable() && list.containsY(y) && x >= 0 && x < width) {
            setScroll(list.offset() - vertical * WaypointListLayout.ROW_HEIGHT);
            return true;
        }
        return super.scrollContent(x, y, horizontal, vertical);
    }

    @Override protected boolean clickContent(double x, double y, int button) {
        if (button == 0 && list.pressScrollbar(x, y, width / 2 - 180)) {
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
        final ButtonWidget[] buttons;
        Waypoint waypoint;
        WaypointPresetPreview icon;
        boolean canTeleport;
        int index, y;

        Row(int left) {
            ButtonWidget select = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
                if (waypoint != null) toggle(waypoint);
            }).dimensions(left - 1, 0, 20, 20).build());
            ButtonWidget teleport = addDrawableChild(ButtonWidget.builder(Text.literal("/tp"), b -> {
                if (waypoint != null) teleportWaypoint(waypoint);
            }).dimensions(left + 239, 0, 33, 20).build());
            ButtonWidget edit = addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("Edit", "Edytuj")), b -> {
                if (waypoint != null) editWaypoint(waypoint);
            }).dimensions(left + 278, 0, 58, 20).build());
            ButtonWidget delete = addDrawableChild(ButtonWidget.builder(Text.literal("✕"), b -> {
                if (waypoint != null) deleteWaypoint(waypoint);
            }).dimensions(left + 342, 0, 20, 20).build());
            buttons = new ButtonWidget[] {select, teleport, edit, delete};
        }

        void bind(Waypoint value) {
            if (waypoint == value) return;
            for (ButtonWidget button : buttons) if (getFocused() == button) setFocused(null);
            closeIcon();
            waypoint = value;
            canTeleport = value != null && WaypointTeleport.available(client, value);
            if (value == null) return;
            WaypointPreset preset = WaypointPresetStore.find(value.presetId());
            if (preset == null || !preset.icon) return;
            if (!preset.pngIcon && !value.iconId().isEmpty()) preset.item = value.iconId();
            icon = new WaypointPresetPreview(preset, textRenderer);
        }

        void show(boolean visible) {
            visible &= waypoint != null;
            for (ButtonWidget button : buttons) button.visible = visible;
            buttons[1].visible = visible && canTeleport;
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

    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }

    @Override public void close() { client.setScreen(parent); }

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
