package org.cha0scollective.powerdock.gametest;

import com.mojang.logging.LogUtils;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.resistor.ResistorBlockEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;

import static org.cha0scollective.powerdock.gametest.OrdinaryWireCheck.absent;
import static org.cha0scollective.powerdock.gametest.OrdinaryWireCheck.force;
import static org.cha0scollective.powerdock.gametest.OrdinaryWireCheck.require;

/** An untouched two-conductor PG circuit. A ticket west of the resistor keeps its side ticking
 * while the source, two chunk boundaries to the east, becomes inaccessible. */
final class OrdinaryWireCircuit {
    private static final BlockPos LOAD = new BlockPos(1615, 150, 2408);
    private static final BlockPos SOURCE = LOAD.east(17);
    private int age;
    private int unloadedTicks;
    private int restoreTick;
    private long loadedMv;
    private long unloadedMv;

    boolean tick(ServerLevel level, ServerPlayer player) {
        ++age;
        if (age == 1) {
            force(level, LOAD.west(16), true);
            force(level, LOAD, true);
            force(level, SOURCE, true);
            place(level, LOAD, "creative_resistor");
            place(level, SOURCE, "creative_voltage_source");
            for (int pin = 0; pin < 2; pin++) place(level, relay(pin), "wire_connector");
            ((ResistorBlockEntity)level.getBlockEntity(LOAD)).setValue(20);
            var source = (CreativeSourceBlockEntity)level.getBlockEntity(SOURCE);
            source.getBehaviour(ScrollValueBehaviour.TYPE).setValue(24);
            source.setChanged();
        } else if (age == 20) {
            var wire = BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire"));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(wire, 64));
            player.setPos(LOAD.getX(), LOAD.getY(), LOAD.getZ() + 1);
            for (int pin = 0; pin < 2; pin++) {
                var connector = new BlockWireEndpoint(relay(pin), 0);
                connect(level, player, new BlockWireEndpoint(SOURCE, pin), connector);
                connect(level, player, connector, new BlockWireEndpoint(LOAD, pin));
            }
        } else if (age == 60) {
            loadedMv = millivolts(level);
            require(loadedMv > 20000, "The loaded 24 V source did not energize the resistor: " + loadedMv);
            force(level, LOAD, false);
            force(level, SOURCE, false);
        } else if (age > 60 && restoreTick == 0) {
            unloadedTicks = absent(level, SOURCE) ? unloadedTicks + 1 : 0;
            if (unloadedTicks == 50) {
                require(level.hasChunkAt(LOAD), "The resistor unloaded alongside the source");
                unloadedMv = millivolts(level);
                require(absent(level, SOURCE), "Measuring the load woke the source");
                force(level, LOAD, true);
                force(level, SOURCE, true);
                restoreTick = age + 80;
            }
        } else if (age == restoreTick) {
            long restoredMv = millivolts(level);
            LogUtils.getLogger().info("WIRE_OBS circuit loadedMv={} remoteUnloadedMv={} reloadedMv={}",
                    loadedMv, unloadedMv, restoredMv);
            return true;
        }
        return false;
    }

    private static BlockPos relay(int pin) {
        return LOAD.offset(8, 0, pin * 2 - 1);
    }

    private static void connect(ServerLevel level, ServerPlayer player, BlockWireEndpoint a, BlockWireEndpoint b) {
        var pos = b.getPos();
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
        var result = IElectric.makeHangingWireConnection(level, a, b, context);
        require(result.consumesAction(), "PG rejected lead from " + a.getPos() + " to " + pos);
    }

    private static long millivolts(ServerLevel level) {
        var a = new BlockWireEndpoint(LOAD, 0).getNode(level);
        var b = new BlockWireEndpoint(LOAD, 1).getNode(level);
        require(a != null && b != null, "The resistor is missing its electrical nodes");
        double voltage = Math.abs(a.getVoltage() - b.getVoltage());
        require(Double.isFinite(voltage), "The resistor voltage is not finite");
        return Math.round(1000 * voltage);
    }

    private static void place(ServerLevel level, BlockPos pos, String name) {
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powergrid:" + name)).defaultBlockState());
    }
}
