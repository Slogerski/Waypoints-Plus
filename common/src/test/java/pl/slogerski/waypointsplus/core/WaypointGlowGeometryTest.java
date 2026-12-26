package pl.slogerski.waypointsplus.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WaypointGlowGeometryTest {
    private record Point(float x, float y, float z, int color, float u, float v) { }

    @Test void roundedGlowKeepsCutCornersAndGradient() {
        List<Point> points = new ArrayList<>();
        int color = WaypointGlowGeometry.color(0xFFC72424, 50);
        WaypointGlowGeometry.roundedRing(points, 0, -20, -8, 20, 8, 3, color, color & 0xFFFFFF,
                (out, matrix, x, y, z, argb) -> out.add(new Point(x, y, z, argb, 0, 0)));
        assertEquals(32, points.size());
        assertEquals(16, points.stream().filter(p -> p.color == color).count());
        assertEquals(16, points.stream().filter(p -> p.color == (color & 0xFFFFFF)).count());
        assertTrue(points.stream().filter(p -> p.color == color).noneMatch(p -> Math.abs(p.x) == 20 && Math.abs(p.y) == 8));
        assertTrue(points.stream().allMatch(p -> Math.abs(p.x) <= 23 && Math.abs(p.y) <= 11));
        for (int x : new int[] {-1, 1}) for (int y : new int[] {-1, 1}) {
            assertTrue(points.stream().anyMatch(p -> p.color == color && p.x == x * 17 && p.y == y * 8));
            assertTrue(points.stream().anyMatch(p -> p.color == color && p.x == x * 20 && p.y == y * 5));
        }
    }

    @Test void everyBeamFaceHasFourDistinctTextureCoordinates() {
        for (double dx : new double[] {-10, 10}) for (double dz : new double[] {-10, 10}) {
            List<Point> points = new ArrayList<>();
            WaypointGlowGeometry.BeamVertex<List<Point>, Integer> emit = (out, matrix, x, y, z, color, u, v, nx, nz) ->
                    out.add(new Point(x, y, z, color, u, v));
            WaypointGlowGeometry.beam(points, 0, -64, 320, 0xB0C72424, dx, dz, emit);
            WaypointGlowGeometry.laser(points, 0, -64, 320, 0x60C72424, 3, dx, dz, emit);
            assertEquals(24, points.size());
            for (int i = 0; i < points.size(); i += 4) {
                int mask = 0;
                for (Point point : points.subList(i, i + 4)) {
                    assertTrue(Float.isFinite(point.x) && Float.isFinite(point.y) && Float.isFinite(point.z));
                    mask |= 1 << ((int) point.u + 2 * (int) point.v);
                }
                assertEquals(15, mask);
            }
        }
    }
}
