package pl.slogerski.waypointsplus.fabric;

import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import pl.slogerski.waypointsplus.core.Waypoint;
import pl.slogerski.waypointsplus.core.WaypointDimensionProjection;
import pl.slogerski.waypointsplus.core.WaypointGrouping;
import pl.slogerski.waypointsplus.core.WaypointIconStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class WaypointRenderPlan {
    private static final double MAX_BILLBOARD_DISTANCE = 24.0;
    private static final float REGROUP_PIXELS = 4;
    private static final WaypointPreset GROUP_LAYOUT = WaypointPreset.designed();

    interface LabelUpdater {
        void update(WaypointLabel label, WaypointSettings settings, double distance);
    }

    private final LabelUpdater updater;
    final WaypointProjection projection = new WaypointProjection();
    final List<PreparedWaypoint> classic = new ArrayList<>();
    final Map<String, PresetBatch> presets = new LinkedHashMap<>();
    final List<SmartStack> stacks = new ArrayList<>();
    private final WaypointGrouping groups = new WaypointGrouping();
    private final SmartWaypointRefresh refresh = new SmartWaypointRefresh();
    private final List<PreparedWaypoint> candidates = new ArrayList<>();
    private long cachedRevision = Long.MIN_VALUE;
    private long cachedLayoutRevision = Long.MIN_VALUE;
    private String cachedServerKey, cachedProfile, cachedDimension;
    private boolean cachedCrossDimensionWaypoints;
    private int cachedSmartDistance;
    private float cachedScale;
    private boolean showDistance, showCoordinates, metersOnly, polish;
    List<PreparedWaypoint> waypoints = List.of();

    WaypointRenderPlan(LabelUpdater updater) {
        this.updater = updater;
    }

    void clear() {
        for (PresetBatch batch : presets.values()) batch.close();
        presets.clear();
        classic.clear();
        candidates.clear();
        groups.clear();
        stacks.clear();
        refresh.reset();
        waypoints = List.of();
        cachedRevision = cachedLayoutRevision = Long.MIN_VALUE;
    }

    void prepare(WaypointConfigStore store, String serverKey, String profile,
                 String dimension, boolean crossDimensionWaypoints) {
        long revision = store.waypointRevision(), layoutRevision = WaypointPresetStore.layoutRevision();
        if (revision == cachedRevision && layoutRevision == cachedLayoutRevision && serverKey.equals(cachedServerKey)
                && profile.equals(cachedProfile) && dimension.equals(cachedDimension)
                && crossDimensionWaypoints == cachedCrossDimensionWaypoints) return;
        Map<String, PresetBatch> previous = new LinkedHashMap<>(presets);
        if (layoutRevision != cachedLayoutRevision) {
            for (PresetBatch batch : previous.values()) batch.close();
            previous.clear();
        }
        presets.clear();
        List<PreparedWaypoint> prepared = new ArrayList<>();
        Map<String, WaypointPreset> definitions = new java.util.HashMap<>();
        for (Waypoint waypoint : store.waypoints(serverKey)) {
            if (!serverKey.equals(waypoint.serverKey()) || !profile.equals(waypoint.profile())) continue;
            double scale = WaypointDimensionProjection.scale(dimension, waypoint.dimension(), crossDimensionWaypoints);
            if (Double.isNaN(scale)) continue;
            DisplayTarget target = new DisplayTarget(Math.floor(waypoint.x() * scale) + 0.5, waypoint.y(),
                    Math.floor(waypoint.z() * scale) + 0.5);
            String presetId = waypoint.presetId();
            PresetBatch batch = null;
            if (!"default".equals(presetId)) {
                WaypointPreset definition = definitions.computeIfAbsent(presetId, WaypointPresetStore::find);
                String item = definition != null && definition.icon && !definition.pngIcon
                        ? waypoint.iconId() : "";
                String batchKey = presetId + "|" + item;
                batch = presets.get(batchKey);
                if (batch == null) {
                    batch = previous.remove(batchKey);
                    if (batch == null && definition != null) {
                        WaypointPreset preset = item.isEmpty() ? definition : new WaypointPreset(definition);
                        if (!item.isEmpty()) preset.item = item;
                        batch = new PresetBatch(preset);
                    }
                    if (batch != null) presets.put(batchKey, batch);
                }
            }
            prepared.add(new PreparedWaypoint(waypoint, target, batch,
                    new WaypointLabel(waypoint, target.x, target.y, target.z, batch == null ? null : batch.preset)));
        }
        for (PresetBatch batch : previous.values()) batch.close();
        classic.clear(); stacks.clear(); candidates.clear(); refresh.reset();
        waypoints = List.copyOf(prepared);
        cachedRevision = store.waypointRevision();
        cachedLayoutRevision = layoutRevision;
        cachedServerKey = serverKey; cachedProfile = profile; cachedDimension = dimension;
        cachedCrossDimensionWaypoints = crossDimensionWaypoints;
    }

    int layout(WaypointSettings settings, Matrix4fc pose, Quaternionfc rotation, boolean flipX,
               double cameraX, double cameraY, double cameraZ, double playerX, double playerY, double playerZ) {
        classic.clear();
        for (PresetBatch batch : presets.values()) {
            batch.visible.clear();
            batch.stackNeeded = false;
        }
        for (SmartStack stack : stacks) stack.memberHovered = false;
        projection.billboards(pose, rotation, flipX);
        boolean grouping = settings.smartWaypoints && WaypointGrouping.canGroup(waypoints.size());
        boolean layoutChanged = showDistance != settings.showDistance || showCoordinates != settings.showCoordinates
                || metersOnly != settings.metersOnly || polish != "pl".equals(settings.language);
        if (layoutChanged || cachedSmartDistance != settings.smartDistance || cachedScale != settings.scale
                || projection.resized()) {
            showDistance = settings.showDistance;
            showCoordinates = settings.showCoordinates;
            metersOnly = settings.metersOnly;
            polish = "pl".equals(settings.language);
            cachedSmartDistance = settings.smartDistance;
            cachedScale = settings.scale;
            refresh.reset();
        }
        double threshold = (double) settings.smartDistance * settings.smartDistance;
        int eligible = 0;
        boolean visibilityChanged = false;
        for (PreparedWaypoint point : waypoints) {
            point.compact = point.updated = false;
            DisplayTarget target = point.target;
            double px = target.x - playerX, py = target.y - playerY, pz = target.z - playerZ;
            point.playerDistanceSquared = px * px + py * py + pz * pz;
            double dx = target.x - cameraX, dy = target.y + 1.5 - cameraY, dz = target.z - cameraZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double factor = distance > MAX_BILLBOARD_DISTANCE ? MAX_BILLBOARD_DISTANCE / distance : 1;
            point.x = (float) (dx * factor);
            point.y = (float) (dy * factor);
            point.z = (float) (dz * factor);
            point.scale = 0.025f * settings.scale * (float) Math.max(1, Math.min(distance, MAX_BILLBOARD_DISTANCE) / 10);
            if (!point.initialized || layoutChanged) update(point, settings);
            point.visible = project(point, point.label);
            point.hoveredMember = point.visible && point.stack != null && point.stack.expanded && projection.containsCenter();
            if (point.hoveredMember) point.stack.memberHovered = true;
            boolean far = grouping && point.playerDistanceSquared > threshold;
            if (far != point.distant && (point.visible || point.stack != null)) refresh.membershipChanged();
            point.distant = far;
            point.eligible = far && point.visible;
            visibilityChanged |= point.eligible != point.candidate;
            if (!point.eligible) continue;
            eligible++;
            point.screenX = (projection.left + projection.right) * 0.5f;
            point.screenY = (projection.top + projection.bottom) * 0.5f;
        }

        grouping = WaypointGrouping.canGroup(eligible);
        if (grouping && !stacks.isEmpty()) {
            for (PreparedWaypoint point : waypoints) {
                if (point.stack != null && point.eligible && point.stack.anchor.eligible && point.movedWithinStack()) {
                    refresh.membershipChanged();
                    break;
                }
            }
        }
        if (refresh.due(grouping, visibilityChanged, System.nanoTime())) rebuild(settings, eligible);
        else if (!grouping && !stacks.isEmpty()) clearStacks();

        for (SmartStack stack : stacks) {
            stack.icons.clear();
            stack.nearest = null;
            stack.size = 0;
        }
        for (PreparedWaypoint point : waypoints) {
            if (!point.visible) continue;
            SmartStack stack = point.stack;
            if (stack != null) {
                stack.size++;
                if (stack.nearest == null || point.playerDistanceSquared < stack.nearest.playerDistanceSquared) {
                    stack.nearest = point;
                }
                if (point.hasIcon()) stack.icons.add(point);
                continue;
            }
            update(point, settings);
            submit(point, point.label);
        }

        int maxStackIcons = 0;
        boolean expanded = false;
        for (SmartStack stack : stacks) {
            int size = stack.icons.size();
            PreparedWaypoint representative = stack.representative = size == 0 ? stack.nearest : stack.icons.get(0);
            if (representative == null) {
                stack.expanded = false;
                continue;
            }
            if (!WaypointGrouping.canGroup(stack.size)) {
                stack.expanded = expanded = true;
                stack.icons.clear();
                continue;
            }
            WaypointLabel label = groupLabel(representative, stack.nearest, stack.size, settings);
            stack.expanded = stack.memberHovered || hovered(representative, label, size);
            if (stack.expanded) {
                expanded = true;
                stack.icons.clear();
                continue;
            }
            maxStackIcons = Math.max(maxStackIcons, size);
            for (int i = 0; i < size; i++) stack.icons.get(i).batch.stackNeeded = true;
            representative.compact = true;
            submit(representative, label);
        }
        if (expanded) {
            for (PreparedWaypoint point : waypoints) {
                if (!point.visible || point.stack == null || !point.stack.expanded) continue;
                update(point, settings);
                submit(point, point.label);
            }
        }
        return maxStackIcons;
    }

    private void update(PreparedWaypoint point, WaypointSettings settings) {
        if (point.updated) return;
        updater.update(point.label, settings, Math.sqrt(point.playerDistanceSquared));
        point.initialized = point.updated = true;
    }

    private boolean project(PreparedWaypoint point, WaypointLabel label) {
        return projection.project(point.x, point.y, point.z, point.scale, label.visualLeft(), label.visualTop(),
                label.visualRight(), label.visualBottom());
    }

    private boolean hovered(PreparedWaypoint point, WaypointLabel label, int iconCount) {
        float top = label.visualTop(), right = label.visualRight();
        if (iconCount > 1) {
            float scale = GROUP_LAYOUT.iconScale;
            float offset = WaypointIconStack.offset(iconCount - 1, scale);
            top = Math.min(top, label.iconY() - offset);
            right = Math.max(right, label.iconX() + 16 * scale + offset);
        }
        return projection.project(point.x, point.y, point.z, point.scale, label.visualLeft(), top, right, label.visualBottom())
                && projection.containsCenter();
    }

    private void submit(PreparedWaypoint point, WaypointLabel label) {
        projection.matrix(label.matrix, point.x, point.y, point.z, point.scale);
        if (point.batch == null) classic.add(point);
        else point.batch.visible.add(point);
    }

    private void clearStacks() {
        stacks.clear();
        for (PreparedWaypoint point : waypoints) point.stack = null;
    }

    private void rebuild(WaypointSettings settings, int eligible) {
        clearStacks();
        candidates.clear();
        groups.begin(projection.width(), projection.height(), eligible, settings.smartDistance);
        for (PreparedWaypoint point : waypoints) {
            point.candidate = point.eligible;
            if (!point.eligible) continue;
            update(point, settings);
            if (!project(point, point.label)) continue;
            int id = groups.add(projection.left, projection.top, projection.right, projection.bottom,
                    point.playerDistanceSquared, point.hasIcon());
            if (id < 0) continue;
            point.group = id;
            candidates.add(point);
        }
        groups.finish();
        for (PreparedWaypoint point : candidates) {
            int id = point.group;
            if (!groups.collapsed(id) || !groups.representative(id) || !groups.denseGroup(id)) continue;
            WaypointLabel label = groupLabel(point, candidates.get(groups.nearestIndex(id)), groups.groupSize(id), settings);
            if (project(point, label)) {
                groups.includeStackBounds(id, projection.left, projection.top, projection.right, projection.bottom);
            }
        }
        groups.finish();
        for (PreparedWaypoint point : candidates) {
            int id = point.group;
            if (!groups.collapsed(id)) continue;
            PreparedWaypoint anchor = candidates.get(groups.representativeIndex(id));
            if (anchor.stack == null) {
                anchor.stack = new SmartStack(anchor);
                stacks.add(anchor.stack);
            }
            point.stack = anchor.stack;
            point.stack.memberHovered |= point.hoveredMember;
            point.offsetX = point.screenX - anchor.screenX;
            point.offsetY = point.screenY - anchor.screenY;
        }
    }

    private WaypointLabel groupLabel(PreparedWaypoint point, PreparedWaypoint nearest, int count, WaypointSettings settings) {
        if (point.smartLabel == null || point.smartLabelSource != nearest || point.smartLabelCount != count
                || point.smartLabelPolish != polish) {
            Waypoint original = nearest.waypoint;
            String name = original.name() + (point.hasIcon() ? " (" + count + ")"
                    : " (+ " + WaypointCountText.others(count - 1, polish) + ")");
            Waypoint grouped = new Waypoint(original.id(), name,
                    original.serverKey(), original.profile(), original.dimension(), original.x(), original.y(),
                    original.z(), original.colorArgb());
            DisplayTarget target = nearest.target;
            point.smartLabel = new WaypointLabel(grouped, target.x, target.y, target.z, point.hasIcon() ? GROUP_LAYOUT : null);
            point.smartLabelSource = nearest;
            point.smartLabelCount = count;
            point.smartLabelPolish = polish;
        }
        updater.update(point.smartLabel, settings, Math.sqrt(nearest.playerDistanceSquared));
        return point.smartLabel;
    }

    static final class DisplayTarget {
        final double x, y, z;
        DisplayTarget(double x, double y, double z) {
            this.x = x; this.y = y; this.z = z;
        }
    }

    static final class PreparedWaypoint {
        final Waypoint waypoint;
        final DisplayTarget target;
        final PresetBatch batch;
        final WaypointLabel label;
        WaypointLabel smartLabel;
        PreparedWaypoint smartLabelSource;
        SmartStack stack;
        boolean initialized, visible, distant, eligible, candidate, compact, updated, smartLabelPolish, hoveredMember;
        int group, smartLabelCount;
        double playerDistanceSquared;
        float x, y, z, scale, screenX, screenY, offsetX, offsetY;

        PreparedWaypoint(Waypoint waypoint, DisplayTarget target, PresetBatch batch, WaypointLabel label) {
            this.waypoint = waypoint; this.target = target; this.batch = batch; this.label = label;
        }

        boolean hasIcon() { return batch != null && batch.preset.icon; }
        WaypointLabel renderLabel() { return compact ? smartLabel : label; }
        float iconScale() { return compact ? GROUP_LAYOUT.iconScale : batch.preset.iconScale; }

        boolean movedWithinStack() {
            return Math.abs(screenX - stack.anchor.screenX - offsetX) > REGROUP_PIXELS
                    || Math.abs(screenY - stack.anchor.screenY - offsetY) > REGROUP_PIXELS;
        }
    }

    static final class SmartStack {
        final WaypointIconStack<PreparedWaypoint> icons = new WaypointIconStack<>(point -> point.playerDistanceSquared);
        final PreparedWaypoint anchor;
        int size;
        PreparedWaypoint representative, nearest;
        boolean expanded, memberHovered;

        SmartStack(PreparedWaypoint anchor) {
            this.anchor = anchor;
        }
    }

    static final class PresetBatch implements AutoCloseable {
        final WaypointPreset preset;
        WaypointPresetIcon icon;
        boolean iconPrepared, stackNeeded;
        final List<PreparedWaypoint> visible = new ArrayList<>();
        PresetBatch(WaypointPreset preset) {
            this.preset = preset;
        }
        @Override public void close() { if (icon != null) icon.close(); visible.clear(); }
    }
}
