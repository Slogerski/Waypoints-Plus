package pl.slogerski.waypointsplus.fabric;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.Blaze3D;

import java.net.URI;

import pl.slogerski.waypointsplus.fabric.remote.RemoteAboutAd;
import pl.slogerski.waypointsplus.fabric.remote.RemoteAboutAdSnapshot;
import pl.slogerski.waypointsplus.fabric.remote.RemoteContentService;
import pl.slogerski.waypointsplus.fabric.remote.RemoteContentSession;
import pl.slogerski.waypointsplus.fabric.remote.RemoteImage;
import pl.slogerski.waypointsplus.fabric.remote.RemoteLinks;

import java.util.Optional;

final class AboutScreen extends Screen {
    private final Screen parent;
    private int left, top;
    private RemoteContentSession<RemoteLinks> linksSession;
    private RemoteContentSession<RemoteAboutAdSnapshot> adSession;
    private RemoteLinks links = RemoteLinks.FALLBACK;
    private RemoteAboutAdSnapshot aboutAd = RemoteAboutAdSnapshot.empty();
    private final RemoteImageTexture adTexture = new RemoteImageTexture("about_ad");
    private final RemoteImageTexture avatarTexture = new RemoteImageTexture("about_avatar");
    private boolean removed;

    AboutScreen(Screen parent) {
        super(Component.literal("Waypoints Plus"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        left = width / 2 - 150;
        top = Math.max(1, height / 2 - 119);
        openRemoteContent();
        addLinkButtons();
        addRenderableWidget(
                Button.builder(Component.literal(UiText.get("Exit", "Wyjdź")), b -> onClose())
                        .pos(left + 10, top + 208)
                        .size(280, 20)
                        .build());
    }

    private void openRemoteContent() {
        if (linksSession != null) return;
        RemoteContentService service = RemoteContentService.getDefault();
        linksSession = service.openLinks();
        adSession = service.openAboutAd();
        links = linksSession.snapshot();
        applyAboutAd(adSession.snapshot());
        linksSession.refresh().thenAccept(this::applyLinksLater);
        adSession.refresh().thenAccept(this::applyAboutAdLater);
    }

    private void applyLinksLater(RemoteLinks value) {
        if (value.equals(links)) return;
        Minecraft.getInstance()
                .execute(
                        () -> {
                            if (Minecraft.getInstance().gui.screen() == this && !removed) {
                                links = value;
                                rebuildButtons();
                            }
                        });
    }

    private void applyAboutAdLater(RemoteAboutAdSnapshot value) {
        Minecraft.getInstance()
                .execute(
                        () -> {
                            if (Minecraft.getInstance().gui.screen() == this && !removed)
                                applyAboutAd(value);
                        });
    }

    private void applyAboutAd(RemoteAboutAdSnapshot value) {
        if (!value.image().equals(aboutAd.image())) updateImage(adTexture, value.image());
        if (!value.avatar().equals(aboutAd.avatar())) updateImage(avatarTexture, value.avatar());
        aboutAd = value;
    }

    private static void updateImage(RemoteImageTexture texture, Optional<RemoteImage> image) {
        if (image.isPresent()) texture.load(image.get().file());
        else texture.close();
    }

    private void rebuildButtons() {
        clearWidgets();
        addLinkButtons();
        addRenderableWidget(
                Button.builder(Component.literal(UiText.get("Exit", "Wyjdź")), b -> onClose())
                        .pos(left + 10, top + 208)
                        .size(280, 20)
                        .build());
    }

    private void addLinkButtons() {
        int right = left + 92;
        addRenderableWidget(
                Button.builder(Component.literal("Modrinth"), b -> open(links.modrinth()))
                        .pos(right, top + 78)
                        .size(63, 20)
                        .build());
        addRenderableWidget(
                Button.builder(Component.literal("CurseForge"), b -> open(links.curseForge()))
                        .pos(right + 67, top + 78)
                        .size(63, 20)
                        .build());
        addRenderableWidget(
                Button.builder(Component.literal("Source"), b -> open(links.source()))
                        .pos(right + 134, top + 78)
                        .size(64, 20)
                        .build());
        Button discord =
                Button.builder(
                                Component.literal(
                                        links.discord().isEmpty()
                                                ? UiText.get(
                                                        "Discord: Unavailable",
                                                        "Discord: niedostępny")
                                                : "Discord"),
                                b -> open(links.discord()))
                        .pos(right, top + 106)
                        .size(63, 20)
                        .build();
        discord.active = !links.discord().isEmpty();
        addRenderableWidget(discord);
        addRenderableWidget(
                Button.builder(Component.literal("Buy Me a Coffee"), b -> open(links.coffee()))
                        .pos(right + 67, top + 106)
                        .size(131, 20)
                        .build());
    }

    @Override
    public void extractBackground(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (pl.slogerski.waypointsplus.core.UiRenderBudget.shouldRenderBlur(
                this, width, height, WaypointsPlusClient.config().settings().menuBackground)) {
            super.extractBackground(graphics, mouseX, mouseY, delta);
        }
    }

    @Override
    public void extractRenderState(
            GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        GuiPalette.panel(graphics, left, top, left + 300, top + 238);
        int avatarX = left + 11, avatarY = top + 35;
        if (!drawImage(graphics, avatarTexture, avatarX, avatarY, 70, 94)) {
            GuiPalette.input(graphics, avatarX, avatarY, 70, 94);
        }
        renderAd(graphics);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.pose().pushMatrix();
        graphics.pose().translate(width / 2.0f, top + 12.0f);
        graphics.pose().scale(1.2f, 1.2f);
        graphics.centeredText(font, title, 0, 0, 0xFFFFFFFF);
        graphics.pose().popMatrix();
        graphics.text(
                font,
                UiText.get("Author: Slogerski", "Autor: Slogerski"),
                left + 92,
                top + 40,
                0xFFFFFFFF,
                true);
        graphics.text(
                font,
                UiText.get("Version: ", "Wersja: ") + version(),
                left + 92,
                top + 56,
                0xFFD9E2F0,
                true);
    }

    private void renderAd(GuiGraphicsExtractor graphics) {
        int x = left + 10, y = top + 134, w = 280, h = 64;
        graphics.fill(x, y, x + w, y + h, 0xA0090D16);
        GuiPalette.inputOutline(graphics, x, y, x + w, y + h);
        if (drawImage(graphics, adTexture, x + 1, y + 1, w - 2, h - 2)) return;
        Optional<RemoteAboutAd> ad = aboutAd.ad();
        String language = WaypointsPlusClient.config().settings().language;
        graphics.centeredText(
                font,
                font.plainSubstrByWidth(
                        ad.map(value -> value.title().forLanguage(language))
                                .orElse("Waypoints Plus"),
                        w - 12),
                x + w / 2,
                y + 18,
                0xFFFFFFFF);
        graphics.centeredText(
                font,
                font.plainSubstrByWidth(
                        ad.map(value -> value.text().forLanguage(language)).orElse(""), w - 12),
                x + w / 2,
                y + 37,
                0xFFCBD5E1);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 1
                && event.x() >= left + 10
                && event.x() < left + 290
                && event.y() >= top + 134
                && event.y() < top + 198) {
            aboutAd.ad()
                    .map(RemoteAboutAd::targetUrl)
                    .filter(url -> !url.isEmpty())
                    .ifPresent(AboutScreen::open);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    private static boolean drawImage(GuiGraphicsExtractor graphics, RemoteImageTexture texture, int x, int y, int w, int h) {
        if (texture.identifier() == null) return false;
        int drawW = w, drawH = h;
        if ((long) texture.width() * h > (long) texture.height() * w) {
            drawH = Math.max(1, Math.round((float) texture.height() * w / texture.width()));
        } else {
            drawW = Math.max(1, Math.round((float) texture.width() * h / texture.height()));
        }
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                texture.identifier(),
                x + (w - drawW) / 2,
                y + (h - drawH) / 2,
                0,
                0,
                drawW,
                drawH,
                drawW,
                drawH,
                drawW,
                drawH);
        return true;
    }

    private static String version() {
        return FabricLoader.getInstance()
                .getModContainer("waypointsplus")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("?");
    }

    private static void open(String url) {
        try {
            Blaze3D.openUri(URI.create(url));
        } catch (IllegalArgumentException ignored) { }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public void removed() {
        if (!removed) {
            removed = true;
            if (linksSession != null) linksSession.close();
            if (adSession != null) adSession.close();
            adTexture.close();
            avatarTexture.close();
            linksSession = null;
            adSession = null;
            links = RemoteLinks.FALLBACK;
            aboutAd = RemoteAboutAdSnapshot.empty();
        }
        super.removed();
    }
}
