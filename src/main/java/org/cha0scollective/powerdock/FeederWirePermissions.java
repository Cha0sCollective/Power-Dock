package org.cha0scollective.powerdock;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.patryk3211.powergrid.collections.ModdedDataComponents;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.IWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.powercord.ICordEndpoint;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

public final class FeederWirePermissions {
    private FeederWirePermissions() {}

    public static boolean maySelect(Level level, @Nullable Player player, ItemStack stack, BlockPos clicked) {
        if (!(level instanceof ServerLevel server)) return true;
        var positions = new LinkedHashSet<BlockPos>();
        positions.add(clicked);
        var pending = stack.get(ModdedDataComponents.CONNECTION_DATA.get());
        if (pending != null) {
            add(positions, pending.endpoint());
            if (pending.hasHalf()) add(positions, pending.half());
        }
        return mayEdit(server, player, positions);
    }

    public static boolean mayConnect(Level level, @Nullable Player player, IWireEndpoint first, IWireEndpoint second) {
        if (!(level instanceof ServerLevel server)) return true;
        var positions = new LinkedHashSet<BlockPos>();
        add(positions, first);
        add(positions, second);
        return mayEdit(server, player, positions);
    }

    private static void add(Set<BlockPos> positions, @Nullable IWireEndpoint endpoint) {
        if (endpoint instanceof ICordEndpoint cord) {
            addBlock(positions, cord.getEndpoint1());
            addBlock(positions, cord.getEndpoint2());
        } else addBlock(positions, endpoint);
    }

    private static void addBlock(Set<BlockPos> positions, @Nullable IWireEndpoint endpoint) {
        if (endpoint instanceof BlockWireEndpoint block) positions.add(block.getPos());
    }

    private static boolean mayEdit(ServerLevel level, @Nullable Player player, Set<BlockPos> positions) {
        boolean feeder = false;
        ArrayList<BlockPos> unloaded = null;
        for (var pos : positions) {
            if (level.hasChunkAt(pos)) {
                var state = level.getBlockState(pos);
                feeder |= state.is(PowerDock.CATENARY_HANGER.get()) || state.is(PowerDock.SINGLE_HANGER.get()) || state.is(PowerDock.HANGER_HEAD.get());
            } else {
                if (unloaded == null) unloaded = new ArrayList<>(2);
                unloaded.add(pos);
            }
        }
        if (unloaded != null) {
            if (!feeder && unloaded.stream().noneMatch(pos -> UnloadedFeederLookup.mayBeFeeder(level, pos))) return true;
            if (player != null) player.displayClientMessage(Component.translatable("message.powerdock.feeder_endpoint_unloaded"), true);
            return false;
        }
        if (!feeder) return true;
        if (player == null) return false;
        var edit = new HangerEditPermissions(level, player);
        for (var pos : positions) if (!edit.endpoint(pos)) {
            player.displayClientMessage(Component.translatable("message.powerdock.feeder_wiring_protected"), true);
            return false;
        }
        return true;
    }
}
