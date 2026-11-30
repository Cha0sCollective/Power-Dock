package org.cha0scollective.powerdock;

import com.mapter.aeroclaims.protect.ProtectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.EventHooks;
import org.patryk3211.powergrid.collections.ModdedBlocks;
import xaero.pac.common.server.api.OpenPACServerAPI;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Valid only for one player action on the server thread. */
final class HangerEditPermissions {
    private final ServerLevel level;
    private final Player player;
    private final boolean checkPlacementEvents;
    private final Set<Face> checked = new HashSet<>();

    private record Face(BlockPos pos, Direction side) {}

    HangerEditPermissions(ServerLevel level, Player player) {
        this(level, player, false);
    }

    static HangerEditPermissions forInstallation(ServerLevel level, Player player) {
        return new HangerEditPermissions(level, player, true);
    }

    private HangerEditPermissions(ServerLevel level, Player player, boolean checkPlacementEvents) {
        this.checkPlacementEvents = checkPlacementEvents;
        this.level = level;
        this.player = player;
    }

    boolean cell(BlockPos pos, Direction side) {
        var face = new Face(pos.immutable(), checkPlacementEvents ? side : Direction.UP);
        if (checked.contains(face)) return true;
        if (player.isSpectator() || !player.mayBuild() || !level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)
                || ModList.get().isLoaded("openpartiesandclaims") && !Opac.mayFitWire(level, player, pos)
                || !level.mayInteract(player, pos)) return false;
        if (checkPlacementEvents) {
            // Only a player installing new hardware invokes other mods' placement listeners.
            if (EventHooks.onBlockPlace(player, BlockSnapshot.create(level.dimension(), level, pos), side)) return false;
        } else if (ModList.get().isLoaded("aeroclaims") && !Aero.mayFitWire(level, player, pos)) return false;
        checked.add(face);
        return true;
    }

    boolean member(BlockPos anchor, HangerFrame.Member part) {
        var axis = part.axis();
        var side = Direction.getNearest(axis.x, axis.y, axis.z);
        return FrameWiring.allCells(Vec3.atLowerCornerOf(anchor), part, pos -> cell(pos, side));
    }

    boolean changedMembers(BlockPos anchor, List<HangerFrame.Member> before, List<HangerFrame.Member> after) {
        var removed = new HashSet<>(before);
        for (var part : after) {
            if (!removed.remove(part) && !member(anchor, part)) return false;
        }
        for (var part : removed) if (!member(anchor, part)) return false;
        return true;
    }

    boolean endpoint(BlockPos pos) {
        if (!cell(pos, Direction.UP)) return false;
        var entity = level.getBlockEntity(pos);
        if (entity instanceof HangerHeadBlockEntity head) {
            var hanger = head.hanger();
            return hanger != null && cell(hanger.getBlockPos(), Direction.UP);
        }
        return !(entity instanceof CatenaryHangerBlockEntity hanger) || cell(hanger.headPosition(), Direction.UP);
    }

    boolean track(List<Vec3> points) {
        for (int i = 1; i < points.size(); i++) {
            if (!segment(points.get(i - 1), points.get(i), 0)) return false;
        }
        return true;
    }

    boolean wires(CatenarySpan span) {
        for (int i = 1; i < span.points.size(); i++) {
            var a = span.points.get(i - 1);
            var b = span.points.get(i);
            if (span.single) {
                if (!segment(a.center(), b.center(), 1.0 / 32)) return false;
                continue;
            }
            if (!segment(a.supply(), b.supply(), 1.0 / 32) || !segment(a.returnWire(), b.returnWire(), 1.0 / 32)) return false;
            if (i == 1 && span.crossoverAtStart && !crossover(a, b)
                    || i == span.points.size() - 1 && span.crossoverAtEnd && !crossover(b, a)) return false;
        }
        return true;
    }

    // Without the original Create track graph, the saved points contain the nominal
    // wire height. Bound the missing rail elevation by the two saved clearances.
    boolean savedRoute(CatenarySpan span, int fromHeight, int toHeight) {
        for (int i = 1; i < span.points.size(); i++) {
            var a = span.points.get(i - 1);
            var b = span.points.get(i);
            for (int clearance = Math.min(fromHeight, toHeight); clearance <= Math.max(fromHeight, toHeight); clearance++) {
                if (!segment(a.center().subtract(0, clearance, 0), b.center().subtract(0, clearance, 0), 0)) return false;
            }
            // The original head snapped to a block edge. Check the small range between
            // nominal and snapped conductor heights while the track is unavailable.
            for (int dy = -1; dy <= 1; dy++) {
                if (span.single) {
                    if (!segment(a.center().add(0,dy,0), b.center().add(0,dy,0), 1.0 / 32)) return false;
                    continue;
                }
                if (!segment(a.supply().add(0, dy, 0), b.supply().add(0, dy, 0), 1.0 / 32)
                        || !segment(a.returnWire().add(0, dy, 0), b.returnWire().add(0, dy, 0), 1.0 / 32)) return false;
            }
        }
        return true;
    }

    private boolean crossover(CatenarySpan.Head joint, CatenarySpan.Head neighbour) {
        var trim = joint.crossoverTrim(neighbour);
        return bridge(trim.supply(), joint.returnWire(), CatenarySpan.SUPPLY_BRIDGE_HEIGHT)
                && bridge(trim.returnWire(), joint.supply(), CatenarySpan.RETURN_BRIDGE_HEIGHT);
    }

    private boolean bridge(Vec3 from, Vec3 to, double rise) {
        var highFrom = from.add(0, rise, 0);
        var highTo = to.add(0, rise, 0);
        return segment(from, highFrom, 1.0 / 32) && segment(highFrom, highTo, 1.0 / 32) && segment(highTo, to, 1.0 / 32);
    }

    private boolean segment(Vec3 from, Vec3 to, double radius) {
        double length = from.distanceTo(to);
        if (!(length <= CatenaryRoute.MAX_LENGTH + 16)) return false;
        int steps = Math.max(1, (int)Math.ceil(length));
        var previous = from;
        for (int i = 1; i <= steps; i++) {
            var next = i == steps ? to : from.lerp(to, (double)i / steps);
            if (!shortSegment(previous, next, radius)) return false;
            previous = next;
        }
        return true;
    }

    private boolean shortSegment(Vec3 from, Vec3 to, double radius) {
        var bounds = new AABB(from, to).inflate(radius);
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))) {
            var box = new AABB(pos).inflate(radius);
            if ((box.contains(from) || box.contains(to) || box.clip(from, to).isPresent()) && !cell(pos, Direction.UP)) return false;
        }
        return true;
    }

    private static final class Aero {
        static boolean mayFitWire(ServerLevel level, Player player, BlockPos pos) {
            // Ask AeroClaims' own placement handler so it applies its configured margin
            // and party provider. This query never enters the global block event bus.
            var probe = new BlockEvent.EntityPlaceEvent(BlockSnapshot.create(level.dimension(), level, pos),
                    level.getBlockState(pos), player);
            ProtectionEvents.onBlockPlace(probe);
            return !probe.isCanceled();
        }
    }

    private static final class Opac {
        static boolean mayFitWire(ServerLevel level, Player player, BlockPos cell) {
            return !OpenPACServerAPI.get(level.getServer()).getChunkProtection()
                    .onEntityPlaceBlock(ModdedBlocks.WIRE_CONNECTOR.getDefaultState(), player, level, cell);
        }
    }
}
