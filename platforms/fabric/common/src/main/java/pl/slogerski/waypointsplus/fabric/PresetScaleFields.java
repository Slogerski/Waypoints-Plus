package pl.slogerski.waypointsplus.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

final class PresetScaleFields<T> {
    private final List<Field<T>> fields = new ArrayList<>(3);
    private final Function<T, String> read;
    private final BiConsumer<T, String> write;
    private boolean syncing;

    PresetScaleFields(Function<T, String> read, BiConsumer<T, String> write) {
        this.read = read;
        this.write = write;
    }

    void clear() { fields.clear(); }
    void add(int part, T widget) { fields.add(new Field<>(part, widget)); }
    boolean syncing() { return syncing; }

    void sync(int part, float scale, T source) {
        String text = format(scale);
        syncing = true;
        try {
            for (Field<T> field : fields) {
                if (field.part == part && field.widget != source && !text.equals(read.apply(field.widget))) {
                    write.accept(field.widget, text);
                }
            }
        } finally {
            syncing = false;
        }
    }

    static String format(float value) {
        String text = Float.toString(value);
        return text.length() - text.indexOf('.') == 2 ? text + "0" : text;
    }

    static float parse(String value) {
        try {
            float scale = Float.parseFloat(value.replace(',', '.'));
            return WaypointPreset.scale(scale) ? scale : Float.NaN;
        } catch (NumberFormatException ignored) {
            return Float.NaN;
        }
    }

    private record Field<T>(int part, T widget) { }
}
