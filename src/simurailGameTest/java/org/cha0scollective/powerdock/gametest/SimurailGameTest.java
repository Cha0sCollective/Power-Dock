package org.cha0scollective.powerdock.gametest;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;
import org.cha0scollective.powerdock.PantographBlockEntity;
import org.patryk3211.powergrid.collections.ModdedItems;
import org.patryk3211.powergrid.electricity.GlobalElectricNetworks;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.sim.ElectricWire;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.kinetics.motor.ElectricMotorBlockEntity;

import java.util.List;
import java.util.ArrayList;

@GameTestHolder("powerdock_simurail")
@PrefixGameTestTemplate(false)
public final class SimurailGameTest {
    @GameTest(template = "empty", timeoutTicks = 850, batch = "simurail_return")
    public static void singleWireReturn(GameTestHelper test) {
        var level = test.getLevel();
        var rail = new BlockPos(24, 120, 24);
        var bogey = rail.above();
        var west = rail.west(6).above(7);
        var east = rail.east(6).above(7);
        var dual = east.east();
        var dualEnd = rail.east(33).above(7);
        var dualSource = dualEnd.offset(0, -4, 3);
        var roof = bogey.above(3);
        var source = west.offset(0, -4, 3);
        var rod = source.south(4);
        track(level, rail, 48);
        level.setBlockAndUpdate(west, state("powerdock:single_wire_hanger"));
        level.setBlockAndUpdate(east, state("powerdock:single_wire_hanger"));
        level.setBlockAndUpdate(dual, state("powerdock:catenary_hanger"));
        level.setBlockAndUpdate(dualEnd, state("powerdock:catenary_hanger"));
        level.setBlockAndUpdate(dualSource, state("powergrid:creative_voltage_source"));
        level.setBlockAndUpdate(source, state("powergrid:creative_voltage_source"));
        for (var pos : BlockPos.betweenClosed(rod.offset(-2,-4,-2), rod.offset(2,-1,2))) {
            level.setBlockAndUpdate(pos, pos.getY() == rod.getY()-4 ?
                    Blocks.STONE.defaultBlockState() : Blocks.COPPER_BLOCK.defaultBlockState());
        }
        level.setBlockAndUpdate(rod, state("powergrid:grounding_rod"));
        level.setBlockAndUpdate(bogey, facing("simurail:physics_bogey", Direction.EAST));
        level.setBlockAndUpdate(bogey.west(), state("powergrid:electric_motor").setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(bogey.above(), Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(bogey.above(2), Blocks.IRON_BLOCK.defaultBlockState());
        var player = FakePlayerFactory.getMinecraft(level);
        var brush = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powerdock:bogey_return_contact")));
        player.setItemInHand(InteractionHand.MAIN_HAND, brush);
        var hit = new BlockHitResult(bogey.getCenter().add(0,0,-.5), Direction.NORTH, bogey, false);
        test.assertTrue(brush.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction()
                && level.getBlockState(bogey.north()).is(state("powerdock:bogey_return_contact").getBlock()),
                "Could not place the return contact on the SimuRail bogey");
        var pickup = facing("powerdock:pantograph", Direction.EAST);
        level.setBlockAndUpdate(roof, pickup.setValue((BooleanProperty) pickup.getBlock().getStateDefinition().getProperty("raised"), true));
        var body = new ServerSubLevel[1];
        var load = new ElectricWire[1];
        var ground = new HangingWireEntity[1];
        var roofReturn = new ElectricWire[1];
        var sawSingle = new boolean[1];
        test.runAtTickTime(15, () -> {
            var first = (CatenaryHangerBlockEntity) level.getBlockEntity(west);
            test.assertTrue(first.linkTo((CatenaryHangerBlockEntity) level.getBlockEntity(east)), "Could not string single wire");
            var second = (CatenaryHangerBlockEntity) level.getBlockEntity(dual);
            test.assertTrue(second.linkTo((CatenaryHangerBlockEntity) level.getBlockEntity(dualEnd)), "Could not string dual wires");
            body[0] = assemble(level, bogey, List.of(bogey, bogey.west(), bogey.north(), bogey.above(), bogey.above(2), roof));
        });
        test.runAtTickTime(50, () -> {
            var center = body[0].getPlot().getCenterBlock();
            assertOnTrack(test, center);
            for (var pos : List.of(source, dualSource)) {
                var voltage = (CreativeSourceBlockEntity) level.getBlockEntity(pos);
                voltage.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE).setValue(120);
                voltage.setValue(120);
            }
            lead(test, source, 0, west, 0);
            lead(test, dualSource, 0, dualEnd, 0);
            lead(test, dualSource, 1, dualEnd, 1);
            load[0] = GlobalElectricNetworks.getWorldNetworks(level).makeSimpleWire(
                    new BlockWireEndpoint(center.above(3), 0), new BlockWireEndpoint(center.north(), 0), 20);
            test.assertTrue(load[0] != null, "Could not wire the onboard load");
        });
        test.runAtTickTime(90, () -> {
            var panto = (PantographBlockEntity) level.getBlockEntity(body[0].getPlot().getCenterBlock().above(3));
            test.assertTrue(panto.connected(), "Pantograph missed the overhead wire");
            test.assertTrue(Math.abs(load[0].current()) < .001, "Current flowed without the generator ground");
            ground[0] = lead(test, source, 1, rod, 0);
        });
        test.runAtTickTime(145, () -> {
            test.assertTrue(Math.abs(load[0].potentialDifference()) > 20 && Math.abs(ground[0].current()) > .001,
                    "Single wire and bogey return did not power the load: " + load[0].potentialDifference() + " V");
            ground[0].discard();
        });
        test.runAtTickTime(185, () -> {
            test.assertTrue(Math.abs(load[0].current()) < .001, "The load kept drawing current after disconnecting the rod");
            var center = body[0].getPlot().getCenterBlock();
            var grid = GlobalElectricNetworks.getWorldNetworks(level);
            // The motor shaft faces directly into the powered bogey.
            grid.makeSimpleWire(new BlockWireEndpoint(center.above(3), 0), new BlockWireEndpoint(center.west(), 0), .04f);
            roofReturn[0] = grid.makeSimpleWire(new BlockWireEndpoint(center.above(3), 1),
                    new BlockWireEndpoint(center.west(), 1), .04f);
            grid.makeSimpleWire(new BlockWireEndpoint(center.north(), 0), new BlockWireEndpoint(center.west(), 1), .04f);
            ground[0] = lead(test, source, 1, rod, 0);
        });
        test.onEachTick(() -> {
            if (test.getTick() < 195) return;
            var center = body[0].getPlot().getCenterBlock();
            var motor = (ElectricMotorBlockEntity) level.getBlockEntity(center.west());
            var axle = (PhysicsBogeyBlockEntity) level.getBlockEntity(center);
            var pos = body[0].logicalPose().transformPosition(center.getCenter());
            double travel = pos.x - bogey.getCenter().x;
            if (test.getTick() == 320)
                test.assertTrue(Math.abs(travel) > .1, "SimuRail stayed parked: motor " + motor.getGeneratedSpeed()
                        + " RPM, bogey " + axle.getSpeed() + " RPM, load " + load[0].potentialDifference() + " V");
            if (travel < 2 || Math.abs(motor.getGeneratedSpeed()) < 1 || Math.abs(axle.getSpeed()) < 1) return;
            assertOnTrack(test, center);
            if (travel < 5 && Math.abs(ground[0].current()) > .001 && Math.abs(roofReturn[0].current()) < .001)
                sawSingle[0] = true;
            if (travel < 14) return;
            test.assertTrue(sawSingle[0] && Math.abs(ground[0].current()) < .001 && Math.abs(roofReturn[0].current()) > .001,
                    "Did not hand off from bogey ground to the overhead return under motor power");
            System.out.println("SimuRail handoff: travel=" + travel + " motorRPM=" + motor.getGeneratedSpeed()
                    + " bogeyRPM=" + axle.getSpeed() + " roofReturnAmps=" + roofReturn[0].current());
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 170, batch = "simurail_jumpers")
    public static void automaticCouplerJumpers(GameTestHelper test) {
        var level = test.getLevel();
        var rail = new BlockPos(24, 120, 88);
        track(level, rail, 14);
        var left = rail.west(3).above();
        var right = rail.east(2).above();
        for (var pos : List.of(left, right))
            level.setBlockAndUpdate(pos, facing("simurail:unpowered_physics_bogey", Direction.EAST));
        for (var pos : List.of(left.above(), left.east().above(), right.above(), right.west().above()))
            level.setBlockAndUpdate(pos, Blocks.IRON_BLOCK.defaultBlockState());
        var a = left.east(2).above();
        var b = right.west(2).above();
        level.setBlockAndUpdate(a, facing("simurail:automatic_coupler", Direction.EAST));
        level.setBlockAndUpdate(b, facing("simurail:copycat_panel_automatic_coupler", Direction.WEST));
        level.setBlockAndUpdate(a.south(), facing("powerdock:rail_jumper", Direction.EAST));
        level.setBlockAndUpdate(b.south(), facing("powerdock:rail_jumper", Direction.WEST));
        var first = new ArrayList<>(List.of(left, left.above(), left.east().above(), a, a.south()));
        var second = new ArrayList<>(List.of(right, right.above(), right.west().above(), b, b.south()));
        boolean withModems = net.neoforged.fml.ModList.get().isLoaded("computercraft");
        if (withModems) {
            first.add(a.south().above());
            second.add(b.south().above());
            level.setBlockAndUpdate(first.getLast(), state("computercraft:wired_modem_full"));
            level.setBlockAndUpdate(second.getLast(), state("computercraft:wired_modem_full"));
        }
        var ends = new BlockPos[2];
        var load = new ElectricWire[1];
        var checkDisconnected = new Runnable[1];
        test.runAtTickTime(15, () -> {
            ends[0] = assemble(level, left, first).getPlot().getCenterBlock().offset(a.subtract(left));
            ends[1] = assemble(level, right, second).getPlot().getCenterBlock().offset(b.subtract(right));
        });
        test.runAtTickTime(45, () -> {
            var coupler = (AutomaticCoupler) level.getBlockEntity(ends[0]);
            test.assertTrue(ends[1].equals(coupler.getCouplerPartner()), "SimuRail cars did not automatically couple");
            var grid = GlobalElectricNetworks.getWorldNetworks(level);
            var positive = new BlockWireEndpoint(ends[0].south(), 0);
            var negative = new BlockWireEndpoint(ends[0].south(), 1);
            var circuit = grid.prepareForConnection(positive, negative);
            var supply = new org.patryk3211.powergrid.electricity.sim.node.CurrentSourceWire(positive.getNode(level), negative.getNode(level), 1);
            supply.setCurrent(24);
            circuit.addWire(supply);
            load[0] = grid.makeSimpleWire(new BlockWireEndpoint(ends[1].south(), 0), new BlockWireEndpoint(ends[1].south(), 1), 20);
        });
        test.runAtTickTime(90, () -> {
            var aCoupler = (AutomaticCoupler) level.getBlockEntity(ends[0]);
            var bCoupler = (AutomaticCoupler) level.getBlockEntity(ends[1]);
            test.assertTrue(ends[1].equals(aCoupler.getCouplerPartner()) && ends[0].equals(bCoupler.getCouplerPartner()),
                    "SimuRail released its couplers: " + aCoupler.getCouplerPartner() + " / " + bCoupler.getCouplerPartner());
            test.assertTrue(Math.abs(load[0].potentialDifference()) > 10, "Coupled jumpers did not carry power: "
                    + level.getBlockState(ends[0].south()) + " / " + level.getBlockState(ends[1].south())
                    + ", load " + load[0].potentialDifference() + " V");
            if (withModems) checkDisconnected[0] = RailJumperDataTest.checkDeckPair(test, ends[0].south(), ends[1].south());
            ((AutomaticCoupler) level.getBlockEntity(ends[0])).removeCouplerPartner();
            level.setBlockAndUpdate(ends[0].above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        test.runAtTickTime(120, () -> {
            test.assertTrue(Math.abs(load[0].potentialDifference()) < .01, "Jumper still powered after uncoupling");
            if (withModems) checkDisconnected[0].run();
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "simurail_dock")
    public static void sideDock(GameTestHelper test) {
        sideDock(test, "powerdock:power_dock");
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "simurail_pin")
    public static void sidePinDock(GameTestHelper test) {
        sideDock(test, "powerdock:pin_dock");
    }

    private static void sideDock(GameTestHelper test, String id) {
        var level = test.getLevel();
        var rail = new BlockPos(24, 120, id.endsWith("pin_dock") ? 56 : 40);
        track(level, rail, 9);
        var bogey = rail.above();
        var port = bogey.above(2);
        var power = port.south();
        level.setBlockAndUpdate(bogey, facing("simurail:physics_bogey", Direction.EAST));
        level.setBlockAndUpdate(bogey.above(), Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(port, state(id).setValue(BlockStateProperties.FACING, Direction.NORTH));
        level.setBlockAndUpdate(power, Blocks.REDSTONE_BLOCK.defaultBlockState());
        var body = new ServerSubLevel[1];
        var station = new BlockPos[1];
        var parked = new net.minecraft.world.phys.Vec3[1];
        test.runAtTickTime(15, () -> body[0] = assemble(level, bogey, List.of(bogey, bogey.above(), port, power)));
        test.runAtTickTime(65, () -> {
            var center = body[0].getPlot().getCenterBlock();
            assertOnTrack(test, center);
            parked[0] = body[0].logicalPose().transformPosition(center.above(2).getCenter());
            station[0] = BlockPos.containing(parked[0]).north(2);
            level.setBlockAndUpdate(station[0], state(id).setValue(BlockStateProperties.FACING, Direction.SOUTH));
            level.setBlockAndUpdate(station[0].north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        test.runAtTickTime(125, () -> {
            var center = body[0].getPlot().getCenterBlock();
            var update = level.getBlockEntity(station[0]).getUpdateTag(level.registryAccess());
            test.assertTrue(update.contains("AdaptivePartner") && level.getBlockState(station[0]).getAnalogOutputSignal(level, station[0]) == 15,
                    "The station did not establish adaptive electrical contact with " + id + " at " + station[0]
                            + ", car at " + body[0].logicalPose().transformPosition(center.above(2).getCenter()));
            assertOnTrack(test, center);
            test.assertTrue(body[0].logicalPose().transformPosition(center.above(2).getCenter()).distanceTo(parked[0]) < .12,
                    "Station docking shifted the carriage");
            level.removeBlock(station[0].north(), false);
        });
        test.runAtTickTime(155, () -> {
            test.assertTrue(level.getBlockState(station[0]).getAnalogOutputSignal(level, station[0]) == 0,
                    "Station dock stayed latched after release");
            test.succeed();
        });
    }

    private static HangingWireEntity lead(GameTestHelper test, BlockPos from, int pin, BlockPos to, int terminal) {
        var level = test.getLevel();
        var wire = HangingWireEntity.create(level, new BlockWireEndpoint(from, pin), new BlockWireEndpoint(to, terminal),
                ModdedItems.INSULATED_COPPER_WIRE.asStack(), .04f);
        test.assertTrue(level.addFreshEntity(wire), "Could not install the PG lead");
        return wire;
    }

    private static void assertOnTrack(GameTestHelper test, BlockPos pos) {
        var bogey = (PhysicsBogeyBlockEntity) test.getLevel().getBlockEntity(pos);
        var axle = bogey.getAxle(true);
        test.assertTrue(axle.hasTrack() && axle.getTrackGraph() != null && axle.getTrackPoint().edge != null,
                "SimuRail axle did not acquire a Create track edge");
    }

    private static ServerSubLevel assemble(ServerLevel level, BlockPos center, List<BlockPos> blocks) {
        var box = net.minecraft.world.level.levelgen.structure.BoundingBox.encapsulatingPositions(blocks).orElseThrow();
        var bounds = new BoundingBox3i(new BlockPos(box.minX(), box.minY(), box.minZ()),
                new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
        return SubLevelAssemblyHelper.assembleBlocks(level, center, blocks, bounds);
    }

    private static void track(ServerLevel level, BlockPos center, int length) {
        for (int chunk = (center.getX()-length)>>4; chunk <= (center.getX()+length)>>4; chunk++)
            level.setChunkForced(chunk, center.getZ() >> 4, true);
        for (int x = -length; x <= length; x++) {
            var rail = center.east(x);
            level.setBlockAndUpdate(rail.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(rail, AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO));
        }
        TrackPropagator.onRailAdded(level, center, level.getBlockState(center));
    }

    private static BlockState state(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState();
    }

    private static BlockState facing(String id, Direction direction) {
        return state(id).setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
    }
}
