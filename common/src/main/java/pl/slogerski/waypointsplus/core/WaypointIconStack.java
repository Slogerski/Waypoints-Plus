package pl.slogerski.waypointsplus.core;

import java.util.Arrays;
import java.util.function.ToDoubleFunction;

public final class WaypointIconStack<T> {
    public static final int PANEL_ORDER = 1;
    public static final int TEXT_ORDER = 2;
    private static final int LIMIT = 4;

    private final Object[] icons = new Object[LIMIT];
    private final ToDoubleFunction<? super T> distanceSquared;
    private int size;

    public WaypointIconStack(ToDoubleFunction<? super T> distanceSquared) {
        this.distanceSquared = distanceSquared;
    }

    public void add(T icon) {
        double distance = distanceSquared.applyAsDouble(icon);
        int position = 0;
        while (position < size && distanceSquared.applyAsDouble(get(position)) <= distance) position++;
        if (position == LIMIT) return;
        int last = Math.min(size, LIMIT - 1);
        for (int i = last; i > position; i--) icons[i] = icons[i - 1];
        icons[position] = icon;
        if (size < LIMIT) size++;
    }

    public void clear() {
        Arrays.fill(icons, 0, size, null);
        size = 0;
    }

    public int size() { return size; }

    @SuppressWarnings("unchecked")
    public T get(int rank) { return (T) icons[rank]; }

    public static int drawOrder(int rank) { return TEXT_ORDER + LIMIT - rank; }

    public static float offset(int rank, float scale) { return rank * 5 * scale; }
}
