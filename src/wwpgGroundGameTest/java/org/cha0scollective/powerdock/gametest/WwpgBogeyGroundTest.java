package org.cha0scollective.powerdock.gametest;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.george_vi.electroenergetics.CEEItems;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;
import org.cha0scollective.powerdock.PantographBlockEntity;
import org.patryk3211.powergrid.collections.ModdedItems;
import org.patryk3211.powergrid.electricity.GlobalElectricNetworks;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.sim.ElectricWire;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.kinetics.motor.ElectricMotorBlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.cha0scollective.powerdock.gametest.SimurailGameTest.*;

@GameTestHolder("powerdock_wwpg_ground")
@PrefixGameTestTemplate(false)
public final class WwpgBogeyGroundTest {
    enum Return { PG_WIRE, CEE_SPOOL, POWER_DOCK }

    @GameTest(template = "empty", batch = "native_pg", timeoutTicks = 450)
    public static void nativeBogeyWithPgWire(GameTestHelper test) { run(test, Return.PG_WIRE); }

    @GameTest(template = "empty", batch = "native_cee", timeoutTicks = 450)
    public static void nativeBogeyWithCeeWire(GameTestHelper test) { run(test, Return.CEE_SPOOL); }

    @GameTest(template = "empty", batch = "brush_control", timeoutTicks = 450)
    public static void powerDockBrushControl(GameTestHelper test) { run(test, Return.POWER_DOCK); }

    @GameTest(template = "empty", batch = "return_switch", timeoutTicks = 180)
    public static void bogeyGroundUpdatesAnAlreadyRunningCircuit(GameTestHelper test) {
        var level = test.getLevel();
        var rail = new BlockPos(24, 120, 5600);
        var bogey = rail.above();
        var brush = bogey.north();
        var west = rail.west(8).above(7);
        var east = rail.east(8).above(7);
        var source = rail.south(5).above();
        var rod = source.south(4);
        track(level, rail, 28);
        level.setBlockAndUpdate(west, state("powerdock:single_wire_hanger"));
        level.setBlockAndUpdate(east, state("powerdock:single_wire_hanger"));
        level.setBlockAndUpdate(source, state("powergrid:creative_voltage_source"));
        placeRod(level, rod);
        level.setBlockAndUpdate(bogey, facing("simurail:physics_bogey", Direction.EAST));
        level.setBlockAndUpdate(brush, facing("powerdock:bogey_return_contact", Direction.NORTH));
        var body = new ServerSubLevel[1];
        var load = new ElectricWire[1];
        test.runAtTickTime(18, () -> body[0] = assemble(level, bogey, List.of(bogey, brush)));
        test.runAtTickTime(45, () -> {
            var supply = (CreativeSourceBlockEntity) level.getBlockEntity(source);
            supply.getBehaviour(ScrollValueBehaviour.TYPE).setValue(120);
            supply.setValue(120);
            lead(test, source, 1, rod, 0);
            // Keep the same load and wires throughout. Only the wheel's contact with a single-wire route changes.
            var onCar = body[0].getPlot().getCenterBlock().north();
            load[0] = GlobalElectricNetworks.getWorldNetworks(level).makeSimpleWire(
                    new BlockWireEndpoint(source, 0), new BlockWireEndpoint(onCar, 0), 100);
            test.assertTrue(load[0] != null, "Could not connect the test load");
        });
        test.runAtTickTime(75, () -> {
            test.assertTrue(Math.abs(load[0].current()) < .001, "Wheel was grounded before the span existed");
            var hanger = (CatenaryHangerBlockEntity) level.getBlockEntity(west);
            test.assertTrue(hanger.linkTo((CatenaryHangerBlockEntity) level.getBlockEntity(east)), "Could not add the span");
        });
        test.runAtTickTime(105, () -> {
            test.assertTrue(Math.abs(load[0].potentialDifference()) > 110, "Closing the bogey return did not energize the load");
            level.removeBlock(west, false);
        });
        test.runAtTickTime(135, () -> {
            test.assertTrue(Math.abs(load[0].current()) < .001, "Opening the bogey return left the load energized");
            test.succeed();
        });
    }

    private static void run(GameTestHelper test, Return mode) {
        test.assertTrue(ModList.get().isLoaded("wwpg") && ModList.get().isLoaded("electroenergetics"), "Missing WWPG or CEE");
        var level = test.getLevel();
        var rail = new BlockPos(24, 120, 5000 + 128 * mode.ordinal());
        var bogey = rail.above();
        var west = rail.west(10).above(7);
        var east = rail.east(38).above(7);
        var source = west.offset(0, -4, 3);
        var rod = source.south(4);
        track(level, rail, 44);
        level.setBlockAndUpdate(west, state("powerdock:single_wire_hanger"));
        level.setBlockAndUpdate(east, state("powerdock:single_wire_hanger"));
        level.setBlockAndUpdate(source, state("powergrid:creative_voltage_source"));
        placeRod(level, rod);
        var blocks = new ArrayList<>(placeCar(level, bogey));
        if (mode == Return.POWER_DOCK) {
            level.setBlockAndUpdate(bogey.north(), facing("powerdock:bogey_return_contact", Direction.NORTH));
            blocks.add(bogey.north());
        }
        var body = new ServerSubLevel[1];
        var supplyLead = new HangingWireEntity[1];
        var rodLead = new HangingWireEntity[1];
        double[] parkedX = new double[1];
        int[] powered = {0};
        long[] cutAt = {-1};
        test.runAtTickTime(18, () -> {
            var first = (CatenaryHangerBlockEntity)level.getBlockEntity(west);
            test.assertTrue(first.linkTo((CatenaryHangerBlockEntity)level.getBlockEntity(east)), "Single-wire span did not link");
            body[0] = assemble(level, bogey, blocks);
        });
        test.runAtTickTime(60, () -> {
            var center = body[0].getPlot().getCenterBlock();
            var axle = (PhysicsBogeyBlockEntity)level.getBlockEntity(center);
            test.assertTrue(axle.hasTrack(), "Bogey did not acquire track");
            var voltage = (CreativeSourceBlockEntity)level.getBlockEntity(source);
            voltage.getBehaviour(ScrollValueBehaviour.TYPE).setValue(120);
            voltage.setValue(120);
            lead(test, source, 0, west, 0);
            supplyLead[0] = lead(test, center.above(3), 0, center.west(), 0);
            rodLead[0] = lead(test, source, 1, rod, 0);
        });
        test.runAtTickTime(90, () -> {
            var center = body[0].getPlot().getCenterBlock();
            var pickup = (PantographBlockEntity)level.getBlockEntity(center.above(3));
            test.assertTrue(pickup.connected(), "Pantograph did not reach the live overhead");
            test.assertTrue(Math.abs(rodLead[0].current()) < .01 && Math.abs(supplyLead[0].current()) < .01,
                    "The motor already had a return path with its negative lead missing");
            System.out.printf("BOGEY_RETURN_MISSING mode=%s supplyAmps=%.5f rodAmps=%.5f%n",
                    mode, supplyLead[0].current(), rodLead[0].current());
            rodLead[0].discard();
            if (mode == Return.POWER_DOCK) lead(test, center.north(), 0, center.west(), 1);
            else installNativeReturn(test, center, mode);
        });
        test.runAtTickTime(125, () -> {
            var center = body[0].getPlot().getCenterBlock();
            test.assertTrue(Math.abs(supplyLead[0].current()) < .01, "Unexpected motor supply current with generator return open");
            parkedX[0] = body[0].logicalPose().transformPosition(center.getCenter()).x;
            rodLead[0] = lead(test, source, 1, rod, 0);
        });
        test.onEachTick(() -> {
            if (test.getTick() <= 125) return;
            var center = body[0].getPlot().getCenterBlock();
            var motor = (ElectricMotorBlockEntity)level.getBlockEntity(center.west());
            var axle = (PhysicsBogeyBlockEntity)level.getBlockEntity(center);
            double travel = body[0].logicalPose().transformPosition(center.getCenter()).x - parkedX[0];
            double volts = new BlockWireEndpoint(center.west(), 0).getNode(level).getVoltage()
                    - new BlockWireEndpoint(center.west(), 1).getNode(level).getVoltage();
            double amps = Math.abs(supplyLead[0].current());
            if (cutAt[0] >= 0) {
                if (test.getTick() < cutAt[0]+18) return;
                test.assertTrue(Math.abs(supplyLead[0].current()) < .01, "Opening the generator ground did not cut supply current: " + amps);
                System.out.printf("BOGEY_GROUND_OPEN mode=%s supplyAmps=%.5f%n", mode, amps);
                test.succeed();
                return;
            }
            double ground = Math.abs(rodLead[0].current());
            boolean driving = volts > 20 && amps > .02 && ground > .02 && Math.abs(motor.getGeneratedSpeed()) > 1
                    && Math.abs(axle.getSpeed()) > 1 && axle.hasTrack();
            if (driving) powered[0]++;
            if (travel > 4 && powered[0] >= 6 && driving) {
                System.out.printf("BOGEY_GROUND_DRIVE mode=%s distance=%.2f motorVolts=%.2f motorRPM=%.1f axleRPM=%.1f motorAmps=%.3f rodAmps=%.3f%n",
                        mode, travel, volts, motor.getGeneratedSpeed(), axle.getSpeed(), amps, ground);
                rodLead[0].discard();
                cutAt[0] = test.getTick();
            } else if (test.getTick() >= 300) {
                test.fail("No sustained traction via " + mode + ": travel=" + travel + " motorV=" + volts + " motorRPM="
                        + motor.getGeneratedSpeed() + " supplyA=" + amps + " rodA=" + ground + " hasTrack=" + axle.hasTrack());
            }
        });
    }

    static void placeRod(ServerLevel level, BlockPos rod) {
        for (var p : BlockPos.betweenClosed(rod.offset(-2,-4,-2), rod.offset(2,-1,2)))
            level.setBlockAndUpdate(p, p.getY() == rod.getY()-4 ? Blocks.STONE.defaultBlockState() : Blocks.COPPER_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(rod, state("powergrid:grounding_rod"));
    }

    static List<BlockPos> placeCar(ServerLevel level, BlockPos bogey) {
        level.setBlockAndUpdate(bogey, facing("simurail:physics_bogey", Direction.EAST));
        level.setBlockAndUpdate(bogey.west(), state("powergrid:electric_motor").setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(bogey.above(), Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(bogey.above(2), Blocks.IRON_BLOCK.defaultBlockState());
        var roof = facing("powerdock:pantograph", Direction.EAST);
        level.setBlockAndUpdate(bogey.above(3), roof.setValue((BooleanProperty)roof.getBlock().getStateDefinition().getProperty("raised"), true));
        return List.of(bogey, bogey.west(), bogey.above(), bogey.above(2), bogey.above(3));
    }

    static int installNativeReturn(GameTestHelper test, BlockPos bogey, Return mode) {
        var level = test.getLevel();
        test.assertTrue(level.getBlockState(bogey).getBlock() instanceof ElectricalDeviceBlock<?>, "SimuRail's CEE bogey integration is missing");
        var device = (ElectricalDeviceBlock<?>)level.getBlockState(bogey).getBlock();
        // Pick the most exposed side post, clear of the motor and the roof support.
        int post = device.getNodePositions(level, bogey, level.getBlockState(bogey)).entrySet().stream()
                .max(Comparator.comparingDouble(p -> p.getValue().z)).orElseThrow().getKey();
        var motor = new BlockWireEndpoint(bogey.west(), 1);
        var terminal = new BlockWireEndpoint(bogey, post);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(bogey.getCenter().add(0, 0, 2));
        if (mode == Return.PG_WIRE) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ModdedItems.INSULATED_COPPER_WIRE.asStack(64));
            for (var endpoint : List.of(motor, terminal)) {
                var electric = IElectric.getAt(level, endpoint.getPos());
                test.assertTrue(electric != null, "WWPG did not expose a PG wire terminal at " + endpoint.getPos());
                var use = context(player, endpoint.getPos(), endpoint.getExactPosition(level));
                test.assertTrue(electric.onWire(level.getBlockState(endpoint.getPos()), use).consumesAction(), "PG wire rejected terminal " + endpoint);
            }
        } else {
            var spool = new ItemStack(CEEItems.COPPER_WIRE_SPOOL.get(), 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, spool);
            for (var endpoint : List.of(motor, terminal)) {
                var use = context(player, endpoint.getPos(), endpoint.getExactPosition(level));
                test.assertTrue(spool.getItem().useOn(use).consumesAction(), "CEE spool rejected terminal " + endpoint);
            }
        }
        test.assertTrue(nativeReturnAttached(level, bogey, post, mode), "Return wire did not attach to the bogey post");
        System.out.printf("BOGEY_GROUND_WIRED mode=%s nativePost=%d%n", mode, post);
        return post;
    }

    static boolean nativeReturnAttached(ServerLevel level, BlockPos bogey, int post, Return mode) {
        var motor = new BlockWireEndpoint(bogey.west(), 1);
        if (mode == Return.CEE_SPOOL)
            return InfrastructureSavedData.load(level).isConnected(new InWorldNode(1, motor.getPos()), new InWorldNode(post, bogey));
        var electric = IElectric.getAt(level, motor.getPos());
        if (electric == null) return false;
        var wires = electric.getBehaviour(level, motor.getPos(), level.getBlockState(motor.getPos())).getConnections().get(motor);
        return wires != null && wires.stream().anyMatch(w -> w.isConnectedTo(bogey, post));
    }

    private static UseOnContext context(Player player, BlockPos pos, Vec3 hit) {
        return new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.SOUTH, pos, false));
    }
}
