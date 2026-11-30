package org.cha0scollective.powerdock;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.automatic_coupler.AutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.automatic_coupler.copycat.CopycatAutomaticCouplerBlockEntity;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyAxle;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlock;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;
import java.util.UUID;

final class SimurailCompatibility {
    private SimurailCompatibility() {}

    static boolean isBogey(Block block) {
        return block instanceof PhysicsBogeyBlock;
    }

    static boolean isRailCarriage(ServerSubLevel body) {
        for (var actor : body.getPlot().getBlockEntityActors()) {
            if (actor instanceof PhysicsBogeyBlockEntity bogey && !bogey.isRemoved()) return true;
        }
        return false;
    }

    @Nullable private static PhysicsBogeyBlockEntity nearestBogey(ServerSubLevel body, BlockPos pickup) {
        PhysicsBogeyBlockEntity nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        // Sable maintains these actors on the carriage, including bogeys that are temporarily off rail.
        for (var actor : body.getPlot().getBlockEntityActors()) {
            if (!(actor instanceof PhysicsBogeyBlockEntity bogey) || bogey.isRemoved()) continue;
            double candidate = bogey.getBlockPos().distSqr(pickup);
            if (candidate < distance || candidate == distance && bogey.getBlockPos().compareTo(nearest.getBlockPos()) < 0) {
                nearest = bogey;
                distance = candidate;
            }
        }
        return nearest;
    }

    @Nullable static RailVehicles.OccupiedRails occupiedRails(ServerSubLevel body, BlockPos pickup) {
        var bogey = nearestBogey(body, pickup);
        if (bogey == null || !bogey.getOptions().enabled) return null;
        return new RailVehicles.OccupiedRails(edge(bogey.getAxle(true)), edge(bogey.getAxle(false)));
    }

    @Nullable private static CatenaryRoute.RailEdge edge(PhysicsBogeyAxle axle) {
        var point = axle.getTrackPoint();
        return axle.hasTrack() && axle.getTrackGraph() != null && point.edge != null
                ? CatenaryRoute.RailEdge.of(point.edge) : null;
    }

    static boolean onReturnRail(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof PhysicsBogeyBlockEntity bogey) || !bogey.getOptions().enabled)
            return false;
        var lines = CatenaryLines.get(level);
        return touchesWireRail(lines, bogey.getAxle(true)) || touchesWireRail(lines, bogey.getAxle(false));
    }

    private static boolean touchesWireRail(CatenaryLines lines, PhysicsBogeyAxle axle) {
        var rail = edge(axle);
        if (rail == null) return false;
        var point = axle.getTrackPoint();
        double length = point.edge.getLength();
        if (length < 1e-6) return false;
        var position = point.edge.getPosition(axle.getTrackGraph(), point.position / length);
        return lines.onSingleWireRail(new RailVehicles.Wheel(position, rail));
    }

    @Nullable static Direction couplerFacing(@Nullable BlockEntity entity) {
        return entity instanceof AutomaticCoupler coupler ? coupler.getFacing() : null;
    }

    @Nullable static RailVehicles.CoupledEnd coupledEnd(@Nullable BlockEntity entity) {
        if (!(entity instanceof AutomaticCoupler coupler) || !coupler.hasCouplerPartner()) return null;
        UUID body;
        if (entity instanceof AutomaticCouplerBlockEntity standard) body = standard.getCouplerPartnerSubLevelID();
        else if (entity instanceof CopycatAutomaticCouplerBlockEntity copycat) body = copycat.getCouplerPartnerSubLevelID();
        else return null;
        var pos = coupler.getCouplerPartner();
        return body == null || pos == null ? null : new RailVehicles.CoupledEnd(body, pos);
    }
}
