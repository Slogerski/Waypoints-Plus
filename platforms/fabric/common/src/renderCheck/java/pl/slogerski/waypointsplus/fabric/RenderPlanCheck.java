package pl.slogerski.waypointsplus.fabric;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;
import pl.slogerski.waypointsplus.core.Waypoint;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.DisplayTarget;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PreparedWaypoint;
import pl.slogerski.waypointsplus.fabric.WaypointRenderPlan.PresetBatch;

import java.util.ArrayList;
import java.util.UUID;

public final class RenderPlanCheck {
    private final WaypointSettings settings = new WaypointSettings();
    private final WaypointRenderPlan plan = new WaypointRenderPlan(this::update);
    private final PresetBatch icons = new PresetBatch(WaypointPreset.singleIcon());
    private final ArrayList<PreparedWaypoint> points = new ArrayList<>();
    private int updates;
    private double distance;

    private RenderPlanCheck() {
        plan.presets.put("icon", icons);
        plan.waypoints = points;
    }

    public static void main(String[] args) {
        colorDefaults();
        shaderDefaults();
        new RenderPlanCheck().turnAway();
        new RenderPlanCheck().separation();
        new RenderPlanCheck().dense();
        new RenderPlanCheck().edgeVisibility();
        new RenderPlanCheck().textOnly();
        new RenderPlanCheck().textPreset();
        new RenderPlanCheck().hover(false);
        new RenderPlanCheck().hover(true);
        new RenderPlanCheck().groupingWhileHovered();
        groupCounts();
        projection(false, false);
        projection(true, false);
        projection(false, true);
    }

    private static void colorDefaults() {
        var settings = new WaypointSettings();
        require(settings.markerArgb == 0xFFFF7500, "New waypoint color");
        settings.markerArgb = 0xCCDBDBD3;
        settings.sanitize();
        require(settings.markerArgb == 0xCCDBDBD3, "Existing color preference must be preserved");
        settings.resetDefaults();
        require(settings.markerArgb == 0xFFFF7500, "Waypoint color after reset");
        var fallback = QuickWaypointClipboard.parse("100 64 -250 Home", "minecraft:overworld", "invalid", false);
        require(fallback != null && "FFFF7500".equals(fallback.colorArgb()), "Clipboard fallback color");
        var selected = QuickWaypointClipboard.parse("100 64 -250 Home", "minecraft:overworld", "#CCDBDBD3", false);
        require(selected != null && "CCDBDBD3".equals(selected.colorArgb()), "Clipboard must preserve the chosen color");
    }

    private static void shaderDefaults() {
        var settings = new WaypointSettings();
        require(settings.shaderMode == WaypointSettings.ShaderMode.AUTO && settings.waypointGlow && settings.laserGlow
                && settings.glowIntensity == 50 && settings.glowDistance == 250, "Shader defaults");
        settings.shaderMode = WaypointSettings.ShaderMode.INTEGRATED;
        settings.waypointGlow = settings.laserGlow = false;
        settings.glowIntensity = 20;
        settings.glowDistance = 100;
        settings.resetShaders();
        require(settings.shaderMode == WaypointSettings.ShaderMode.AUTO && settings.waypointGlow && settings.laserGlow
                && settings.glowIntensity == 50 && settings.glowDistance == 250, "Shader defaults reset");
    }

    private void turnAway() {
        add(300, false);
        for (int i = 0; i < 10; i++) {
            frame(0, 0);
            require(plan.classic.size() == 1, "Waypoint returns to view");
            plan.projection.begin(new Matrix4f().perspective(1.2f, 16f / 9, 0.05f, 1024),
                    new Matrix4f(), 960, 540);
            plan.layout(settings, new Matrix4f(), new Quaternionf(), false, 0, 65.5, 0, 0, 64, 0);
            require(plan.classic.isEmpty() && icons.visible.isEmpty() && plan.stacks.isEmpty(),
                    "No stale marker geometry behind the camera");
        }
    }

    private void separation() {
        add(300, true);
        add(600, false);
        add(900, false);
        frame(0, 0);
        require(plan.stacks.size() == 1 && plan.classic.isEmpty(), "Overlapping group");
        require(icons.visible.get(0).compact, "Group layout");
        require(icons.visible.get(0).iconScale() == WaypointPreset.designed().iconScale, "Designed icon scale");
        frame(500, 500);
        require(plan.stacks.isEmpty() && plan.classic.size() == 2 && icons.visible.isEmpty(), "Hidden representative");
        frame(0, 0);
        require(plan.stacks.size() == 1, "Regroup after returning");
        frame(175, 175);
        require(plan.stacks.isEmpty() && plan.classic.size() == 2 && icons.visible.size() == 1, "Separated on screen");
        frame(0, 0);
        settings.smartDistance = 300;
        frame(0, 0);
        require(plan.stacks.isEmpty(), "Exact distance threshold");
        settings.smartWaypoints = false;
        frame(0, 40);
        require(Math.abs(distance - Math.hypot(40, 900)) < 0.001, "Player-relative distance");
    }

    private void dense() {
        for (int i = 0; i < 1000; i++) add(300 + i, (i & 1) != 0);
        frame(0, 0);
        require(plan.stacks.size() == 1 && plan.stacks.get(0).icons.size() == 4, "Bounded icon stack");
        frame(0, 0);
        require(plan.classic.isEmpty() && icons.visible.size() == 1 && updates == 1, "Hidden label updates");
        require(distance == 300 && icons.visible.get(0).target.z == 301, "Separate nearest text and icon");
        require(icons.visible.get(0).smartLabelCount == 1000, "Group count");
        require(groupName(icons.visible.get(0)).equals("Point (1000)"), "Icon group count remains unchanged");
    }

    private void edgeVisibility() {
        for (int i = 0; i < 1000; i++) add(300, false);
        add(1000, false);
        PreparedWaypoint edge = points.get(1000);
        points.set(1000, new PreparedWaypoint(edge.waypoint, new DisplayTarget(1360, 64, 1000), null, edge.label));
        long start = System.nanoTime();
        frame(0, 0);
        require(plan.stacks.size() == 1 && plan.stacks.get(0).size == 1000, "Separate marker near screen edge");
        var refresh = (SmartWaypointRefresh) get(plan, "refresh");
        var stack = plan.stacks.get(0);
        for (int i = 0; i < 32; i++) {
            double camera = (i & 1) == 0 ? -50 : 0;
            frame(camera, 0);
            require(points.get(1000).visible == (camera == 0), "Screen edge transition");
            if (System.nanoTime() - start < 100_000_000L) {
                require(plan.stacks.get(0) == stack && updates <= 2, "Unrelated edge changes must not rebuild the group");
            }
        }
        refresh.reset();
        frame(0, 0);
        require(plan.stacks.get(0) != stack, "Explicit refresh after screen edge changes");
    }

    private void textOnly() {
        for (int i = 0; i < 24; i++) add(300 + i, false);
        frame(0, 0);
        require(plan.stacks.size() == 1 && plan.stacks.get(0).icons.size() == 0, "Text-only group");
        require(plan.classic.size() == 1 && icons.visible.isEmpty(), "Single classic group label");
        PreparedWaypoint representative = plan.classic.get(0);
        require(representative == points.get(0) && representative.compact, "Nearest text representative");
        WaypointLabel cached = representative.renderLabel();
        require(get(cached, "preset") == null && (boolean) get(cached, "classic"), "Fastest group layout");
        require(groupName(representative).equals("Point (+ 23 others)"), "English group suffix");
        frame(0, 0);
        require(representative.renderLabel() == cached && updates == 1, "Cached text-only group");
        frame(0, 0, 700);
        representative = plan.classic.get(0);
        require(representative == points.get(23), "Text representative follows nearest member");
        settings.language = "pl";
        frame(0, 0, 700);
        require(groupName(representative).equals("Point (+ 23 inne)"), "Polish group suffix");
        settings.language = "en";
        frame(0, 0, 700);
        require(groupName(representative).equals("Point (+ 23 others)"), "Group language refresh");
        settings.smartWaypoints = false;
        frame(0, 0);
        require(plan.stacks.isEmpty() && plan.classic.size() == 24, "Disable text grouping");
        for (PreparedWaypoint point : points) require(point.renderLabel() == point.label, "Original labels restored");
        settings.smartWaypoints = true;
        frame(0, 0);
        require(plan.stacks.size() == 1 && plan.classic.size() == 1, "Re-enable text grouping");
        settings.smartDistance = 400;
        frame(0, 0);
        require(plan.stacks.isEmpty() && plan.classic.size() == 24, "Text grouping distance");
    }

    private void textPreset() {
        icons.preset.icon = false;
        for (int i = 0; i < 3; i++) add(300 + i, true);
        frame(0, 0);
        require(plan.stacks.size() == 1 && plan.classic.isEmpty() && icons.visible.size() == 1,
                "Text-only custom preset group");
        require(get(icons.visible.get(0).renderLabel(), "preset") == null, "Custom text group uses Fastest");
        require(groupName(icons.visible.get(0)).equals("Point (+ 2 others)"), "Custom text group suffix");
        require(!icons.stackNeeded && !icons.iconPrepared, "No icon work for text group");
    }

    private void hover(boolean icon) {
        add(300, icon);
        add(600, false);
        add(900, false);
        frame(0, 0);
        var stack = plan.stacks.get(0);
        require(!stack.expanded, "Group stays collapsed away from crosshair");
        frame(0, 0, 0, true);
        require(stack.expanded && stack.icons.size() == 0, "Expand hovered group");
        require(plan.classic.size() + icons.visible.size() == 3, "Show individual group members");
        for (PreparedWaypoint point : points) require(point.renderLabel() == point.label, "Original member layouts");
        frame(0, 0, 0, true);
        require(stack.expanded && plan.stacks.get(0) == stack, "Stable expanded group");
        frame(40, 0, 0, true);
        stack = plan.stacks.get(0);
        require(stack.expanded && stack.memberHovered, "Hover expanded member");
        frame(0, 0);
        require(!plan.stacks.get(0).expanded, "Collapse after leaving group");
        frame(0, 0, 0, true);
        stack = plan.stacks.get(0);
        require(stack.expanded, "Expand again without a keybind");
        ((SmartWaypointRefresh) get(plan, "refresh")).reset();
        frame(40, 0, 0, true);
        require(plan.stacks.get(0) != stack && plan.stacks.get(0).expanded
                && plan.stacks.get(0).memberHovered, "Keep member hover through regrouping");
        frame(175, 0);
        require(plan.stacks.isEmpty() && plan.classic.size() + icons.visible.size() == 3, "Regroup after moving apart");
        frame(0, 0);
        frame(0, 0, 0, true);
        settings.smartWaypoints = false;
        frame(0, 0, 0, true);
        require(plan.stacks.isEmpty() && plan.classic.size() + icons.visible.size() == 3, "Disable while expanded");
        settings.smartWaypoints = true;
        frame(0, 0);
        require(plan.stacks.size() == 1 && !plan.stacks.get(0).expanded
                && plan.classic.size() + icons.visible.size() == 1, "Restore collapsed group immediately");
        frame(0, 0, 0, true);
        require(plan.stacks.get(0).expanded && plan.classic.size() + icons.visible.size() == 3,
                "Hover after re-enabling grouping");
    }

    private void groupingWhileHovered() {
        add(300, false);
        add(600, false);
        add(900, false);
        add(250, false);
        frame(0, 0, 0, true);
        require(plan.stacks.size() == 1 && plan.stacks.get(0).expanded, "Create and expand group immediately");
        require(plan.stacks.get(0).size == 3 && plan.classic.size() == 4, "Nearby marker stays separate");
        var stack = plan.stacks.get(0);
        ((SmartWaypointRefresh) get(plan, "refresh")).reset();
        frame(0, 0, 0, true);
        require(plan.stacks.get(0) != stack && plan.stacks.get(0).expanded, "Scheduled grouping continues during hover");
        frame(0, 0, -1, true);
        require(plan.stacks.get(0).size == 4 && plan.stacks.get(0).expanded, "New distant member joins during hover");
        frame(0, 0, 350, true);
        require(plan.stacks.isEmpty() && plan.classic.size() == 4, "Distance changes remove ineligible group");
        plan.clear();
        require(plan.stacks.isEmpty() && plan.classic.isEmpty(), "Clear hover with render cache");
    }

    private static void groupCounts() {
        require(WaypointCountText.others(1, false).equals("1 other"), "English singular additional count");
        require(WaypointCountText.others(23, false).equals("23 others"), "English plural additional count");
        require(WaypointCountText.others(1, true).equals("1 inny"), "Polish singular additional count");
        for (int count : new int[] {2, 4, 22, 23, 24, 122}) {
            require(WaypointCountText.others(count, true).equals(count + " inne"), "Polish additional count: " + count);
        }
        for (int count : new int[] {5, 11, 12, 14, 21, 25, 112, 114}) {
            require(WaypointCountText.others(count, true).equals(count + " innych"), "Polish additional count: " + count);
        }
    }

    private static String groupName(PreparedWaypoint point) {
        return ((Waypoint) get(point.renderLabel(), "waypoint")).name();
    }

    private static Object get(Object value, String name) {
        try {
            var field = value.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private void add(int z, boolean icon) {
        Waypoint waypoint = new Waypoint(UUID.randomUUID(), "Point", "test", "minecraft:overworld",
                0, 64, z, "FFFFFFFF");
        var target = new DisplayTarget(0, 64, z);
        var label = new WaypointLabel(waypoint, 0, 64, z, icon ? icons.preset : null);
        points.add(new PreparedWaypoint(waypoint, target, icon ? icons : null, label));
    }

    private void frame(double cameraX, double playerX) {
        frame(cameraX, playerX, 0);
    }

    private void frame(double cameraX, double playerX, double playerZ) {
        frame(cameraX, playerX, playerZ, false);
    }

    private void frame(double cameraX, double playerX, double playerZ, boolean centered) {
        updates = 0;
        var rotation = new Quaternionf().rotationY((float) Math.PI);
        var pose = new Matrix4f().rotation(rotation).transpose();
        plan.projection.begin(new Matrix4f().perspective((float) Math.toRadians(70), 960f / 540, 0.05f, 1024)
                        .m21(centered ? 0 : 0.25f),
                new Matrix4f(), 960, 540);
        plan.layout(settings, pose, rotation, false, cameraX, 65.5, 0, playerX, 64, playerZ);
    }

    private void update(WaypointLabel label, WaypointSettings settings, double distance) {
        this.distance = distance;
        updates++;
        set(label, "left", -30f);
        set(label, "right", 30f);
        set(label, "top", -10f);
        set(label, "bottom", 10f);
    }

    private static void set(Object value, String name, Object fieldValue) {
        try {
            var field = value.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(value, fieldValue);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static void projection(boolean flip, boolean tilted) {
        var projection = new Matrix4f().perspective(1.2f, 16f / 9, 0.05f, 1024);
        var camera = new Quaternionf().rotationY(0.3f);
        var pose = new Matrix4f().rotation(camera).transpose();
        if (tilted) pose.rotateX(0.15f);
        var view = new WaypointProjection();
        view.begin(projection, new Matrix4f(), 960, 540);
        view.billboards(pose, camera, flip);
        require(view.project(0, 0, -20, 0.05f, -23, -12, 42, 18), "Visible quad");
        var model = new Matrix4f();
        view.matrix(model, 0, 0, -20, 0.05f);
        var transform = new Matrix4f(projection).mul(model);
        for (int i = 0; i < 4; i++) {
            var corner = new Vector4f((i & 1) == 0 ? -23 : 42, i < 2 ? -12 : 18, 0, 1).mul(transform);
            float x = 480 * (1 + corner.x / corner.w), y = 270 * (1 - corner.y / corner.w);
            require(x >= view.left - 0.001f && x <= view.right + 0.001f
                    && y >= view.top - 0.001f && y <= view.bottom + 0.001f, "Projected bounds");
        }
        require(!view.project(0, 0, 20, 0.05f, -23, -12, 42, 18), "Behind camera");
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
