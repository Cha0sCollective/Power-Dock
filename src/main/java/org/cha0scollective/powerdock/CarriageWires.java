package org.cha0scollective.powerdock;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.collections.ModdedEntities;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.BlockWireEntity;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.electricity.wire.IWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.WireEndpointType;
import org.patryk3211.powergrid.electricity.wire.WireEntity;
import org.patryk3211.powergrid.electricity.wire.registry.WireRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;

public final class CarriageWires {
    private CarriageWires() {}

    private static AABB plotBounds(ServerSubLevel body) {
        var box = body.getPlot().getBoundingBox();
        return new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
    }

    public static Map<UUID, Vec3> surfaceAnchors(ServerLevel level, ServerSubLevel body) {
        var center = Vec3.atLowerCornerOf(body.getPlot().getCenterBlock());
        var result = new HashMap<UUID, Vec3>();
        for (var lead : level.getEntitiesOfClass(BlockWireEntity.class, plotBounds(body).inflate(1))) {
            if (Sable.HELPER.getContaining(level, lead.blockPosition()) == body
                    && internalEndpoint(level, body, lead.getEndpoint1()) && internalEndpoint(level, body, lead.getEndpoint2()))
                result.put(lead.getUUID(), lead.position().subtract(center));
        }
        return result;
    }

    public static void removePackedWires(ServerLevel level, ServerSubLevel body) {
        // Loconautics already captured this plot. Discard internal leads before block
        // removal can turn them into loose wire segments or drop recoverable copper.
        for (var wire : level.getEntitiesOfClass(WireEntity.class, plotBounds(body))) {
            if ((wire.getType() == ModdedEntities.BLOCK_WIRE.get() || wire.getType() == ModdedEntities.HANGING_WIRE.get())
                    && internalEndpoint(level, body, wire.getEndpoint1()) && internalEndpoint(level, body, wire.getEndpoint2()))
                wire.discard();
        }
    }

    private static boolean internalEndpoint(ServerLevel level, ServerSubLevel body, IWireEndpoint endpoint) {
        return endpoint instanceof BlockWireEndpoint block && Sable.HELPER.getContaining(level, block.getPos()) == body;
    }

    public static void restoreAnchors(ServerLevel level, UUID bodyId, Map<UUID, Vec3> anchors) {
        var container = SubLevelContainer.getContainer(level);
        if (container == null || !(container.getSubLevel(bodyId) instanceof ServerSubLevel body)) return;
        var center = Vec3.atLowerCornerOf(body.getPlot().getCenterBlock());
        for (var entry : anchors.entrySet()) {
            if (level.getEntity(entry.getKey()) instanceof BlockWireEntity lead
                    && internalEndpoint(level, body, lead.getEndpoint1()) && internalEndpoint(level, body, lead.getEndpoint2())) {
                lead.setPos(center.add(entry.getValue()));
                lead.bakeBoundingBoxes();
            }
        }
    }

    public static List<WireEntity> place(ServerLevel level, CompoundTag structure, Vec3i size, BlockPos origin, StructurePlaceSettings settings) {
        var entities = structure.getList("entities", Tag.TAG_COMPOUND);
        var placed = new ArrayList<WireEntity>();
        for (int i = 0; i < entities.size(); i++) {
            var entry = entities.getCompound(i);
            var saved = entry.getCompound("nbt");
            boolean surface = "powergrid:block_wire".equals(saved.getString("id"));
            if (!surface && !"powergrid:hanging_wire".equals(saved.getString("id"))) continue;

            Vec3 absolute = position(saved, "Pos");
            Vec3 relative = position(entry, "pos");
            if (absolute == null || relative == null) continue;
            // Vanilla saves both positions. Their difference is the old plot origin, even
            // for hanging leads whose entity was in world space and whose terminals were in the plot.
            var oldOrigin = BlockPos.containing(absolute.subtract(relative).add(0.5, 0.5, 0.5));
            var a = endpoint(saved.getCompound("Endpoint1"), oldOrigin, size, origin, settings);
            var b = endpoint(saved.getCompound("Endpoint2"), oldOrigin, size, origin, settings);
            if (a == null || b == null) continue;
            var from = a.getElectricBehaviour(level);
            var to = b.getElectricBehaviour(level);
            if (from == null || to == null || !from.hasTerminal(a.getTerminal()) || !to.hasTerminal(b.getTerminal())
                    || from.hasConnection(a, b)) continue;

            var item = saved.getCompound("Item");
            var id = ResourceLocation.tryParse(item.getString("Id"));
            if (id == null || item.getInt("Count") < 1 || BuiltInRegistries.ITEM.getOptional(id)
                    .filter(wire -> WireRegistry.forItem(level, wire) != null).isEmpty()) continue;

            var data = new CompoundTag();
            data.put("Item", item.copy());
            data.putInt("Color", saved.getInt("Color"));
            data.putFloat("Temperature", saved.getFloat("Temperature"));
            data.put("Endpoint1", a.serialize());
            data.put("Endpoint2", b.serialize());
            WireEntity wire;
            Vec3 start;
            if (surface) {
                if (relative.x < -1 || relative.x > size.getX() + 1 || relative.y < -1 || relative.y > size.getY() + 1
                        || relative.z < -1 || relative.z > size.getZ() + 1) continue;
                ListTag route = rotatedSegments(saved, settings);
                if (route.isEmpty()) continue;
                data.put("Segments", route);
                start = StructureTemplate.transform(relative, settings.getMirror(), settings.getRotation(),
                        settings.getRotationPivot()).add(Vec3.atLowerCornerOf(origin));
                wire = new BlockWireEntity(ModdedEntities.BLOCK_WIRE.get(), level);
            } else {
                if (saved.contains("PlacedLength", Tag.TAG_ANY_NUMERIC)) data.putFloat("PlacedLength", saved.getFloat("PlacedLength"));
                start = a.getExactPosition(level);
                wire = new HangingWireEntity(ModdedEntities.HANGING_WIRE.get(), level);
            }
            var pos = new ListTag();
            pos.add(DoubleTag.valueOf(start.x));
            pos.add(DoubleTag.valueOf(start.y));
            pos.add(DoubleTag.valueOf(start.z));
            data.put("Pos", pos);
            // Keep the fresh entity UUID. The same creative item can be placed more than once.
            wire.load(data);
            if (level.addFreshEntity(wire)) placed.add(wire);
            else wire.discard();
        }
        return placed;
    }

    @Nullable
    private static BlockWireEndpoint endpoint(CompoundTag tag, BlockPos oldOrigin, Vec3i size, BlockPos origin,
                                              StructurePlaceSettings settings) {
        var pos = tag.getIntArray("Pos");
        if (!tag.contains("Type", Tag.TAG_ANY_NUMERIC) || tag.getInt("Type") != WireEndpointType.BLOCK.ordinal()
                || pos.length != 3 || !tag.contains("Terminal", Tag.TAG_ANY_NUMERIC)) return null;
        var local = new BlockPos(pos[0], pos[1], pos[2]).subtract(oldOrigin);
        if (local.getX() < 0 || local.getX() >= size.getX() || local.getY() < 0 || local.getY() >= size.getY()
                || local.getZ() < 0 || local.getZ() >= size.getZ()) return null;
        return new BlockWireEndpoint(origin.offset(StructureTemplate.calculateRelativePosition(settings, local)), tag.getInt("Terminal"));
    }

    @Nullable
    private static Vec3 position(CompoundTag tag, String key) {
        var list = tag.getList(key, Tag.TAG_DOUBLE);
        if (list.size() != 3) return null;
        var pos = new Vec3(list.getDouble(0), list.getDouble(1), list.getDouble(2));
        return Double.isFinite(pos.x) && Double.isFinite(pos.y) && Double.isFinite(pos.z) ? pos : null;
    }

    private static ListTag rotatedSegments(CompoundTag saved, StructurePlaceSettings settings) {
        var segments = saved.getList("Segments", Tag.TAG_COMPOUND);
        var result = new ListTag();
        for (int i = 0; i < segments.size(); i++) {
            var point = segments.getCompound(i);
            int index = point.getInt("Direction");
            if (index < 0 || index >= 6 || point.getInt("Length") <= 0) return new ListTag();
            var direction = settings.getRotation().rotate(settings.getMirror().mirror(Direction.from3DDataValue(index)));
            result.add(new BlockWireEntity.Point(direction, point.getInt("Length")).serialize());
        }
        return result;
    }
}
