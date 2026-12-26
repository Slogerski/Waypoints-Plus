package pl.slogerski.waypointsplus.fabric;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

final class PresetItemScreen extends ScaledScreen {
    private static final int ROW_COUNT = 6;
    private static final int ROW_TOP = 74;
    private static final int ROW_STEP = 24;
    private final Screen parent;
    private final Consumer<String> onSelection;
    private final Map<String, PresetIconArt> iconArt = new HashMap<>();
    private final PresetIconGrid<DrawContext> iconGrid = new PresetIconGrid<>(PresetIcons.BUILT_IN) {
        @Override protected void fill(DrawContext context, int left, int top, int right, int bottom, int color) {
            context.fill(left, top, right, bottom, color);
        }

        @Override protected void text(DrawContext context, String label, int x, int y, int color) {
            context.drawTextWithShadow(textRenderer, label, x, y, color);
        }

        @Override protected void icon(DrawContext context, PresetIcons.Entry entry, int x, int y) {
            iconArt.computeIfAbsent(entry.id(), PresetIconArt::new).draw(context, x, y);
        }

        @Override protected void clip(DrawContext context, int left, int top, int right, int bottom) {
            context.enableScissor(left, top, right, bottom);
        }

        @Override protected void unclip(DrawContext context) {
            context.disableScissor();
        }
    };
    private final List<Choice> items = new ArrayList<>();
    private final List<ButtonWidget> rows = new ArrayList<>();
    private final List<ButtonWidget> iconButtons = new ArrayList<>();
    private List<PresetIconGrid.Tile> shownIconTiles = List.of();
    private List<Choice> filtered = List.of();
    private ButtonWidget iconsTab, itemsTab;
    private TextFieldWidget search;
    private boolean showIcons = true;
    private int left, top;
    private String query = "";

    PresetItemScreen(Screen parent, Consumer<String> onSelection) {
        super(Text.literal(UiText.get("Select Icon", "Wybierz ikonę")));
        this.parent = parent;
        this.onSelection = onSelection;
    }

    @Override protected void init() {
        configureScale();
        iconButtons.clear();
        shownIconTiles = List.of();
        left = width / 2 - 160;
        top = Math.max(2, (height - 268) / 2);
        iconGrid.position(left + 12, top + 72, WaypointsPlusClient.config().recentIcons());
        iconsTab = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> selectTab(true))
                .dimensions(left + 12, top + 25, 145, 18).build());
        itemsTab = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> selectTab(false))
                .dimensions(left + 163, top + 25, 145, 18).build());
        search = new TextFieldWidget(textRenderer, left + 15, top + 54, 290, 10,
                Text.literal(UiText.get("Search", "Szukaj")));
        search.setDrawsBackground(false);
        search.setMaxLength(64);
        search.setText(query);
        search.setChangedListener(value -> { query = value; filter(); });
        addDrawableChild(search);

        rows.clear();
        for (int i = 0; i < ROW_COUNT; i++) {
            int index = i;
            rows.add(addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
                if (index >= filtered.size()) return;
                onSelection.accept(filtered.get(index).id);
                close();
            }).dimensions(left + 12, top + ROW_TOP + i * ROW_STEP, 296, 20).build()));
        }
        addDrawableChild(ButtonWidget.builder(Text.literal(UiText.get("Back", "Wróć")), button -> close())
                .dimensions(left + 90, top + 238, 140, 20).build());
        updateTabs();
        filter();
        setInitialFocus(search);
    }

    private void selectTab(boolean icons) {
        if (showIcons == icons) return;
        showIcons = icons;
        if (!showIcons && items.isEmpty()) loadItems();
        updateTabs();
        if (query.isEmpty()) filter();
        else search.setText("");
    }

    private void updateTabs() {
        iconsTab.setMessage(Text.literal((showIcons ? "> " : "") + UiText.get("Icons", "Ikony")));
        itemsTab.setMessage(Text.literal((showIcons ? "" : "> ") + UiText.get("Items", "Przedmioty")));
    }

    private void loadItems() {
        for (var id : Registries.ITEM.getIds()) {
            var item = Registries.ITEM.get(id);
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item);
            items.add(new Choice(id.toString(), item.getName().getString(), stack));
        }
        items.sort(Comparator.comparing(Choice::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Choice::id));
    }

    private void filter() {
        String term = query.toLowerCase(Locale.ROOT).trim();
        if (showIcons) iconGrid.filter(query);
        filtered = showIcons ? List.of() : items.stream()
                .filter(choice -> choice.name.toLowerCase(Locale.ROOT).contains(term) || choice.id.contains(term))
                .limit(ROW_COUNT).toList();
        for (int i = 0; i < rows.size(); i++) {
            ButtonWidget row = rows.get(i);
            row.visible = i < filtered.size();
            if (row.visible) row.setMessage(Text.literal(textRenderer.trimToWidth(filtered.get(i).name, 194)));
        }
        updateIconButtons();
    }

    private void updateIconButtons() {
        List<PresetIconGrid.Tile> tiles = showIcons ? iconGrid.visibleTiles() : List.of();
        if (shownIconTiles == tiles) return;
        for (ButtonWidget button : iconButtons) {
            if (getFocused() == button) setFocused(null);
            remove(button);
        }
        iconButtons.clear();
        shownIconTiles = tiles;
        for (PresetIconGrid.Tile tile : tiles) {
            iconButtons.add(addSelectableChild(ButtonWidget.builder(Text.literal(tile.entry().label()), button -> selectIcon(tile.entry()))
                    .dimensions(tile.x(), tile.top(), tile.width(), tile.height()).build()));
        }
    }

    private void selectIcon(PresetIcons.Entry icon) {
        onSelection.accept(icon.id());
        WaypointsPlusClient.config().rememberIcon(icon);
        close();
    }

    @Override protected boolean clickContent(double x, double y, int button) {
        if (!showIcons || !iconGrid.click(x, y, button)) return super.clickContent(x, y, button);
        updateIconButtons();
        return true;
    }

    @Override protected boolean scrollContent(double x, double y, double horizontal, double vertical) {
        if (!showIcons || !iconGrid.scroll(x, y, horizontal, vertical)) return super.scrollContent(x, y, horizontal, vertical);
        updateIconButtons();
        return true;
    }

    @Override protected boolean dragContent(double x, double y, int button, double dx, double dy) {
        if (!showIcons || !iconGrid.drag(x, y, button)) return super.dragContent(x, y, button, dx, dy);
        updateIconButtons();
        return true;
    }

    @Override protected boolean releaseContent(double x, double y, int button) {
        return iconGrid.release(button) || super.releaseContent(x, y, button);
    }

    @Override protected void renderContent(DrawContext context, int mouseX, int mouseY, float delta) {
        GuiPalette.panel(context, left, top, left + 320, top + 268);
        GuiPalette.textInput(context, left + 10, top + 49, 300, 18);
        super.renderContent(context, mouseX, mouseY, delta);
        if (showIcons) iconGrid.draw(context, mouseX, mouseY);
        for (int i = 0; i < filtered.size(); i++) {
            Choice choice = filtered.get(i);
            int y = top + ROW_TOP + i * ROW_STEP;
            context.drawItem(choice.item, left + 19, y + 2);
        }
        WaypointSettingsScreen.drawLargeTitle(context, textRenderer, title, width / 2f, top + 7);
    }

    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) { }
    @Override public void close() { client.setScreen(parent); }

    private record Choice(String id, String name, ItemStack item) { }
}
