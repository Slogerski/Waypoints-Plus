package pl.slogerski.waypointsplus.fabric;

import java.util.HashSet;
import java.util.Set;

final class PresetIconCatalogCheck {
    private PresetIconCatalogCheck() { }

    static void run() {
        Set<String> ids = new HashSet<>(), textures = new HashSet<>();
        for (PresetIcons.Entry icon : PresetIcons.BUILT_IN) {
            require(ids.add(icon.id()), "Duplicate icon ID");
            require(textures.add(icon.texture()), "Duplicate icon texture");
            require(icon.id().matches("waypointsplus:[a-z0-9_]+"), "Invalid icon ID");
            require(icon.texture().matches("waypointsplus:textures/icons/[a-z0-9_]+\\.png"), "Invalid icon texture path");
            require(icon.size() == 16 || icon.size() == 32 || icon.size() == 64, "Unsupported icon size");
            require(icon.category() != null && !icon.name().isBlank() && !icon.polishName().isBlank(), "Missing icon label or category");
            require(PresetIcons.find(icon.id()) == icon && icon.searchText().contains(icon.id()), "Icon lookup or search failed");
        }
        require(PresetIcons.find("waypointsplus:missing") == null, "Unknown icons must not resolve to a different ID");
        require(PresetIcons.find("waypointsplus:cave") == null, "Retired cave icon must stay out of the catalog");
        require("32x32".equals(PresetIcons.searchKey(" 32×32 ")), "Resolution search normalization");
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
