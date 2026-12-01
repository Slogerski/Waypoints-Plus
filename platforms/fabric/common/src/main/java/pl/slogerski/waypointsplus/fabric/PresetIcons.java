package pl.slogerski.waypointsplus.fabric;

import java.util.List;
import java.util.Locale;

final class PresetIcons {
    static final List<Entry> BUILT_IN = List.of(
            new Entry("waypointsplus:home", "Home", "Dom", "waypointsplus:textures/icons/home.png", 32, Category.BASIC),
            new Entry("waypointsplus:door", "Door", "Drzwi", "waypointsplus:textures/icons/door.png", 32, Category.BASIC),
            new Entry("waypointsplus:heart", "Heart", "Serce", "waypointsplus:textures/icons/heart.png", 32, Category.BASIC),
            new Entry("waypointsplus:food", "Food", "Jedzenie", "waypointsplus:textures/icons/food.png", 32, Category.BASIC),
            new Entry("waypointsplus:sword", "Sword", "Miecz", "waypointsplus:textures/icons/sword.png", 32, Category.BASIC),
            new Entry("waypointsplus:pickaxe", "Pickaxe", "Kilof", "waypointsplus:textures/icons/pickaxe.png", 32, Category.BASIC),
            new Entry("waypointsplus:alliance", "Alliance", "Sojusz", "waypointsplus:textures/icons/alliance.png", 32, Category.SOCIAL_UTILITY),
            new Entry("waypointsplus:community", "Community", "Społeczność", "waypointsplus:textures/icons/community.png", 32, Category.SOCIAL_UTILITY),
            new Entry("waypointsplus:fight", "Fight", "Walka", "waypointsplus:textures/icons/fight.png", 32, Category.SOCIAL_UTILITY),
            new Entry("waypointsplus:flag", "Flag", "Flaga", "waypointsplus:textures/icons/flag.png", 32, Category.SOCIAL_UTILITY),
            new Entry("waypointsplus:question", "Question", "Pytajnik", "waypointsplus:textures/icons/question.png", 32, Category.SOCIAL_UTILITY),
            new Entry("waypointsplus:exclamation", "Exclamation", "Wykrzyknik", "waypointsplus:textures/icons/exclamation.png", 32, Category.SOCIAL_UTILITY)
    );

    private PresetIcons() { }

    static Entry find(String id) {
        for (Entry icon : BUILT_IN) {
            if (icon.id().equals(id)) return icon;
        }
        return null;
    }

    static String searchKey(String value) {
        return value.trim().toLowerCase(Locale.ROOT).replace('×', 'x');
    }

    enum Category {
        BASIC("Basic", "Podstawowe"),
        INFORMATIONAL("Informational", "Informacyjne"),
        SOCIAL_UTILITY("Social / Utility", "Społeczne / Użytkowe");

        private final String english, polish;

        Category(String english, String polish) {
            this.english = english;
            this.polish = polish;
        }

        String label() { return UiText.get(english, polish); }
        String searchText() { return english + " " + polish; }
    }

    record Entry(String id, String name, String polishName, String texture, int size, Category category) {
        String resolution() { return size + "x" + size; }
        String label() { return UiText.get(name, polishName); }
        String searchText() { return searchKey(name + " " + polishName + " " + id + " " + resolution() + " " + category.searchText()); }
    }
}
