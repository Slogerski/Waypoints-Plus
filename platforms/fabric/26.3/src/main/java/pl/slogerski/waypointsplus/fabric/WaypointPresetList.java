package pl.slogerski.waypointsplus.fabric;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

final class WaypointPresetList extends AbstractWidget {
    private static final int ROW_HEIGHT = 26;
    private final Font font;
    private final Consumer<WaypointPreset> onStar;
    private final List<Preset> presets;
    private final String defaultPreset;
    private final Consumer<String> onSelection;
    private String selected = "default";
    private int scroll;
    private boolean draggingScrollbar;

    WaypointPresetList(Font font, int x, int y, int width, int height, Consumer<WaypointPreset> onStar,
                       String selected, Consumer<String> onSelection) {
        super(x, y, width, height, Component.literal(UiText.get("Presets", "Szablony")));
        this.font = font;
        this.onStar = onStar;
        this.selected = selected;
        this.onSelection = onSelection;
        presets = WaypointPresetStore.list().stream().map(preset -> new Preset(preset,
                new PresetIconArt(preset.item))).toList();
        defaultPreset = PresetPreferences.defaultId(WaypointsPlusClient.config().settings());
    }

    int scrollPosition() { return scroll; }

    void restoreScroll(int value) {
        if (value < 0) {
            value = 0;
            for (int i = 0; i < presets.size(); i++) {
                if (!selected.equals(presets.get(i).data().id)) continue;
                value = i * ROW_HEIGHT - Math.max(0, (listBottom() - listTop() - ROW_HEIGHT) / 2);
                break;
            }
        }
        scroll = Math.max(0, Math.min(maxScroll(), value));
    }

    private int listTop() {
        return getY() + 29;
    }

    private int listBottom() {
        return getBottom() - 7;
    }

    private int maxScroll() {
        return Math.max(0, presets.size() * ROW_HEIGHT - (listBottom() - listTop()));
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        GuiPalette.panel(context, getX(), getY(), getRight(), getBottom());
        context.centeredText(font, getMessage(), getX() + width / 2, getY() + 11, 0xFFE0E0E0);
        context.enableScissor(getX() + 5, listTop(), getRight() - 5, listBottom());
        for (int i = 0; i < presets.size(); i++) {
            int rowY = listTop() + i * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT <= listTop() || rowY >= listBottom()) continue;
            Preset preset = presets.get(i);
            int left = getX() + 6;
            int right = getRight() - (maxScroll() > 0 ? 10 : 6);
            boolean selectedRow = selected.equals(preset.data().id);
            boolean hoveredRow = mouseX >= left && mouseX < right && mouseY >= Math.max(rowY, listTop())
                    && mouseY < Math.min(rowY + ROW_HEIGHT - 3, listBottom());
            GuiPalette.input(context, left, rowY, right - left, ROW_HEIGHT - 3,
                    selectedRow ? 0xFFB8BCC2 : hoveredRow ? 0xFF757575 : 0xFF322A2A);
            int marker = PresetPreferences.marker(selectedRow, defaultPreset.equals(preset.data().id));
            if (marker != 0) {
                context.fill(left + 1, rowY + 2, left + 2, rowY + ROW_HEIGHT - 5, marker);
                context.fill(left + 2, rowY + 3, left + 3, rowY + ROW_HEIGHT - 6, marker);
            }
            preset.icon().draw(context, left + 5, rowY + 3);
            String label = font.plainSubstrByWidth(preset.data().displayName(), Math.max(0, right - left - (onStar == null ? 29 : 43)));
            context.text(font, label, left + 25, rowY + 7, selectedRow ? 0xFFFFFFFF : 0xFFB0B0B0);
            boolean favorite = preset.data().favorite;
            if (onStar != null) context.centeredText(font, favorite ? "★" : "☆", right - 10, rowY + 7,
                    favorite ? 0xFFF1CE67 : 0xFF999999);
        }
        context.disableScissor();
        if (maxScroll() > 0) {
            int trackHeight = listBottom() - listTop();
            int thumbHeight = Math.max(12, trackHeight * trackHeight / (presets.size() * ROW_HEIGHT));
            int thumbY = listTop() + (trackHeight - thumbHeight) * scroll / maxScroll();
            context.fill(getRight() - 7, listTop(), getRight() - 4, listBottom(), 0x55353535);
            context.fill(getRight() - 7, thumbY, getRight() - 4, thumbY + thumbHeight, 0xFF9B9B9B);
        }
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (!active || !visible || button != InputConstants.MOUSE_BUTTON_LEFT || !isMouseOver(mouseX, mouseY)
                || mouseY < listTop() || mouseY >= listBottom()) return false;
        if (maxScroll() > 0 && mouseX >= getRight() - 9) {
            draggingScrollbar = true;
            moveScrollbar(mouseY);
            return true;
        }
        int index = ((int) mouseY - listTop() + scroll) / ROW_HEIGHT;
        if (index < 0 || index >= presets.size()) return false;
        int rowY = listTop() + index * ROW_HEIGHT - scroll;
        if (mouseY >= rowY + ROW_HEIGHT - 3 || mouseX < getX() + 6) return false;
        int right = getRight() - (maxScroll() > 0 ? 10 : 6);
        if (mouseX >= right) return false;
        if (onStar != null && mouseX >= right - 20) {
            onStar.accept(presets.get(index).data());
        } else {
            selected = presets.get(index).data().id;
            onSelection.accept(selected);
        }
        playDownSound(net.minecraft.client.Minecraft.getInstance().getSoundManager());
        return true;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (!isMouseOver(mouseX, mouseY) || maxScroll() == 0) return false;
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) (vertical * ROW_HEIGHT)));
        return true;
    }

    private void moveScrollbar(double mouseY) {
        double progress = (mouseY - listTop()) / (listBottom() - listTop());
        scroll = (int) Math.round(Math.max(0, Math.min(1, progress)) * maxScroll());
    }

    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double deltaX, double deltaY) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (!draggingScrollbar || button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        moveScrollbar(mouseY);
        return true;
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (!draggingScrollbar || button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        draggingScrollbar = false;
        return true;
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput builder) {
        defaultButtonNarrationText(builder);
    }

    private record Preset(WaypointPreset data, PresetIconArt icon) { }
}
