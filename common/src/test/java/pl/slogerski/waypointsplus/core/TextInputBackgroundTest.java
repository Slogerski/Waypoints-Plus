package pl.slogerski.waypointsplus.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TextInputBackgroundTest {
    private record Rect(int left, int top, int right, int bottom, int color) { }
    private static final TextInputBackground.Fill<List<Rect>> FILL =
            (out, left, top, right, bottom, color) -> out.add(new Rect(left, top, right, bottom, color));

    @Test void usesUniformSixtyPercentOpacityWithoutOverlappingFills() {
        for (int[] size : new int[][] {{12, 10}, {75, 20}, {300, 24}}) {
            List<Rect> rectangles = new ArrayList<>();
            int x = -3, y = 7, width = size[0], height = size[1];
            TextInputBackground.draw(rectangles, x, y, width, height, FILL);
            assertEquals(3, rectangles.size());
            assertTrue(rectangles.stream().allMatch(rect -> rect.color == 0x99000000));
            for (int row = y; row < y + height; row++) {
                for (int column = x; column < x + width; column++) {
                    int count = 0;
                    for (Rect rect : rectangles) {
                        if (column >= rect.left && column < rect.right && row >= rect.top && row < rect.bottom) count++;
                    }
                    boolean cut = (row < y + 2 || row >= y + height - 2)
                            && (column < x + 2 || column >= x + width - 2);
                    assertEquals(cut ? 0 : 1, count);
                }
            }
        }
    }

    @Test void ignoresEmptyFields() {
        List<Rect> rectangles = new ArrayList<>();
        TextInputBackground.draw(rectangles, 0, 0, 0, 20, FILL);
        TextInputBackground.draw(rectangles, 0, 0, 75, -1, FILL);
        assertTrue(rectangles.isEmpty());
    }
}
