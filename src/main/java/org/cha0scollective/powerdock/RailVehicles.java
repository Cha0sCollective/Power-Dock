package org.cha0scollective.powerdock;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;
import java.util.UUID;

final class RailVehicles {
    private static final boolean SIMURAIL = ModList.get().isLoaded("simurail");

    private RailVehicles() {}

    record CoupledEnd(UUID bodyId, BlockPos knucklePos) {}
    record Wheel(Vec3 position, CatenaryRoute.RailEdge edge) {}
    record OccupiedRails(@Nullable CatenaryRoute.RailEdge leading, @Nullable CatenaryRoute.RailEdge trailing) {}

    static boolean isRailCarriage(@Nullable ServerSubLevel body) {
        return LoconauticsCompatibility.isRailCarriage(body)
                || SIMURAIL && body != null && SimurailCompatibility.isRailCarriage(body);
    }

    static boolean acceptsReturn(Block block) {
        return block instanceof AbstractBogeyBlock || SIMURAIL && SimurailCompatibility.isBogey(block);
    }

    static boolean onReturnRail(ServerLevel level, ServerSubLevel body, BlockPos pos) {
        var block = level.getBlockState(pos).getBlock();
        if (SIMURAIL && SimurailCompatibility.isBogey(block))
            return SimurailCompatibility.onReturnRail(level, pos);
        if (!(block instanceof AbstractBogeyBlock)) return false;
        var wheel = LoconauticsCompatibility.wheel(body, pos);
        return wheel != null && CatenaryLines.get(level).onSingleWireRail(wheel);
    }

    @Nullable static OccupiedRails occupiedRails(ServerSubLevel body, BlockPos pickup) {
        if (SIMURAIL) {
            var rails = SimurailCompatibility.occupiedRails(body, pickup);
            if (rails != null) return rails;
        }
        return LoconauticsCompatibility.occupiedRails(body);
    }

    @Nullable static Direction couplerFacing(@Nullable BlockEntity entity) {
        if (LoconauticsCompatibility.isKnuckle(entity))
            return entity.getBlockState().getValue(RailJumperBlock.FACING);
        return SIMURAIL ? SimurailCompatibility.couplerFacing(entity) : null;
    }

    @Nullable static CoupledEnd coupledEnd(@Nullable BlockEntity entity) {
        if (LoconauticsCompatibility.isKnuckle(entity)) return LoconauticsCompatibility.coupledEnd(entity);
        return SIMURAIL ? SimurailCompatibility.coupledEnd(entity) : null;
    }
}
