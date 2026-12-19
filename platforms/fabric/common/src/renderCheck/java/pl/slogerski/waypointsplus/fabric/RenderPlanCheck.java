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
        set(plan, "cachedHasIcons", true);
    }

    public static void main(String[] args) {
        new RenderPlanCheck().separation();
        new RenderPlanCheck().dense();
        projection(false, false);
        projection(true, false);
        projection(false, true);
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
    }

    private void add(int z, boolean icon) {
        Waypoint waypoint = new Waypoint(UUID.randomUUID(), "Point", "test", "minecraft:overworld",
                0, 64, z, "FFFFFFFF");
        var target = new DisplayTarget(0, 64, z);
        var label = new WaypointLabel(waypoint, 0, 64, z, icon ? icons.preset : null);
        points.add(new PreparedWaypoint(waypoint, target, icon ? icons : null, label));
    }

    private void frame(double cameraX, double playerX) {
        updates = 0;
        var rotation = new Quaternionf().rotationY((float) Math.PI);
        var pose = new Matrix4f().rotation(rotation).transpose();
        plan.projection.begin(new Matrix4f().perspective((float) Math.toRadians(70), 960f / 540, 0.05f, 1024),
                new Matrix4f(), 960, 540);
        plan.layout(settings, pose, rotation, false, cameraX, 65.5, 0, playerX, 64, 0);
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
