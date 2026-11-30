package org.cha0scollective.powerdock.gametest;

import com.crystaelix.simurail.content.automatic_coupler.AutomaticCoupler;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.lycoris.loconautics.trainphysics.spawn.SableTrainSpawner;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;
import org.cha0scollective.powerdock.PantographBlockEntity;
import org.patryk3211.powergrid.electricity.GlobalElectricNetworks;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.sim.ElectricWire;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.kinetics.motor.ElectricMotorBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.cha0scollective.powerdock.gametest.SimurailGameTest.*;

@GameTestHolder("powerdock_train_routes")
@PrefixGameTestTemplate(false)
public final class TrainRouteGameTest {
    private static final BlockPos REAR = new BlockPos(-2, 1, 0);

    private static ServerSubLevel engine(ServerLevel level, BlockPos bogey, boolean withJumper) {
        level.setBlockAndUpdate(bogey, facing("simurail:physics_bogey", Direction.EAST));
        level.setBlockAndUpdate(bogey.west(), state("powergrid:electric_motor").setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(bogey.above(), Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(bogey.above(2), Blocks.IRON_BLOCK.defaultBlockState());
        var roof = facing("powerdock:pantograph", Direction.EAST);
        level.setBlockAndUpdate(bogey.above(3), roof.setValue((BooleanProperty) roof.getBlock().getStateDefinition().getProperty("raised"), true));
        var blocks = new ArrayList<>(List.of(bogey, bogey.west(), bogey.above(), bogey.above(2), bogey.above(3)));
        if (withJumper) {
            var end = bogey.offset(REAR);
            level.setBlockAndUpdate(end.east(), Blocks.IRON_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(end, facing("simurail:automatic_coupler", Direction.WEST));
            level.setBlockAndUpdate(end.south(), facing("powerdock:rail_jumper", Direction.WEST));
            blocks.addAll(List.of(end.east(), end, end.south()));
        }
        return assemble(level, bogey, blocks);
    }

    private static void supply(GameTestHelper test, BlockPos hanger) {
        var level = test.getLevel();
        var source = hanger.offset(0, -4, 3);
        level.setBlockAndUpdate(source, state("powergrid:creative_voltage_source"));
        var generator = (CreativeSourceBlockEntity) level.getBlockEntity(source);
        generator.getBehaviour(ScrollValueBehaviour.TYPE).setValue(120);
        generator.setValue(120);
        for (int pin = 0; pin < 2; pin++) lead(test, source, pin, hanger, pin);
    }

    private static ElectricWire connect(ServerLevel level, BlockPos a, int pin, BlockPos b, int otherPin, float ohms) {
        var wire = GlobalElectricNetworks.getWorldNetworks(level).makeSimpleWire(
                new BlockWireEndpoint(a, pin), new BlockWireEndpoint(b, otherPin), ohms);
        if (wire == null) throw new IllegalStateException("Could not wire " + a + " to " + b);
        return wire;
    }

    private static ElectricWire traction(ServerLevel level, BlockPos center) {
        connect(level, center.above(3), 0, center.west(), 0, .04f);
        return connect(level, center.above(3), 1, center.west(), 1, .04f);
    }

    private static void link(GameTestHelper test, BlockPos a, BlockPos b) {
        var level = test.getLevel();
        test.assertTrue(((CatenaryHangerBlockEntity)level.getBlockEntity(a)).linkTo((CatenaryHangerBlockEntity)level.getBlockEntity(b)),
                "Could not string overhead span " + a + " to " + b);
    }

    private static Vec3 position(ServerSubLevel body) {
        return body.logicalPose().transformPosition(body.getPlot().getCenterBlock().getCenter());
    }

    private static void releaseRoute(ServerLevel level, BlockPos from, BlockPos to) {
        for (int chunk = from.getX() >> 4; chunk <= to.getX() >> 4; chunk++)
            level.setChunkForced(chunk, from.getZ() >> 4, false);
    }

    @GameTest(template="empty", timeoutTicks=900, batch="simurail_turnout")
    public static void poweredTurnout(GameTestHelper test) {
        var level = test.getLevel();
        var rail = new BlockPos(0, 120, 4104);
        var yard = new CatenaryPassingLoopGameTest.Fixture(test, rail);
        yard.place();
        var body = new ServerSubLevel[1];
        var current = new ElectricWire[1];
        int[] samples = new int[2];
        double[] minimumVolts = {Double.POSITIVE_INFINITY};
        test.runAtTickTime(25, () -> {
            yard.linkRoutes();
            supply(test, yard.west);
            body[0] = engine(level, rail.east(5).above(), false);
        });
        test.runAtTickTime(65, () -> current[0] = traction(level, body[0].getPlot().getCenterBlock()));
        test.onEachTick(() -> {
            if (current[0] == null) return;
            var pos = position(body[0]);
            var center = body[0].getPlot().getCenterBlock();
            var bogey = (PhysicsBogeyBlockEntity)level.getBlockEntity(center);
            bogey.setRemoteRightSteerOverride(center.above(), 15);
            if (pos.x < 8) return;
            var axle = bogey.getAxle(true);
            test.assertTrue(axle.hasTrack() && axle.getTrackPoint().edge != null, "Axle lost the rail at " + pos);
            var pickup = (PantographBlockEntity)level.getBlockEntity(center.above(3));
            double volts = motorVoltage(level, center);
            test.assertTrue(pickup.connected() && Math.abs(volts) > 20, "Overhead traction power dropped at " + pos + ": " + volts + " V");
            minimumVolts[0] = Math.min(minimumVolts[0], Math.abs(volts));
            if (pos.x > 18 && pos.x < 34) {
                if (axle.getTrackPoint().edge.isTurn()) samples[0]++;
                if (pos.z - rail.getZ() > 4 && Math.abs(current[0].current()) > .01) samples[1]++;
            }
            if (pos.x >= 32) test.assertTrue(samples[1] > 0, "Train took the wrong branch or lost power: " + pos + " " + current[0].current());
            if (pos.x < 54) return;
            test.assertTrue(Math.abs(pos.z - rail.getCenter().z) < .5 && samples[0] > 0 && samples[1] >= 3
                    && Math.abs(current[0].current()) > .01, "No powered return to the main line: " + pos);
            System.out.printf("TURNOUT_PASS curveTicks=%d poweredBranchTicks=%d rejoinX=%.2f amps=%.3f minimumVolts=%.2f%n",
                    samples[0], samples[1], pos.x, current[0].current(), minimumVolts[0]);
            releaseRoute(level, rail, rail.east(66));
            test.succeed();
        });
    }

    @GameTest(template="empty", timeoutTicks=4000, batch="simurail_unattended_default")
    public static void unattendedDefaultGoesDormant(GameTestHelper test) { new Unattended(test, false).run(); }

    @GameTest(template="empty", timeoutTicks=4000, batch="simurail_unattended_ticket")
    public static void unattendedBogeyTicket(GameTestHelper test) { new Unattended(test, true).run(); }

    private static double motorVoltage(ServerLevel level, BlockPos center) {
        return new BlockWireEndpoint(center.west(), 0).getNode(level).getVoltage()
                - new BlockWireEndpoint(center.west(), 1).getNode(level).getVoltage();
    }

    private static final class Unattended {
        final GameTestHelper test;
        final ServerLevel level;
        final boolean ticket;
        final BlockPos start, feeder, middle, destination;
        final List<BlockPos> hangers = new ArrayList<>();
        UUID vehicle;
        long launch;
        double departureX, furthest;
        boolean middleLoaded, destinationLoaded, bodyAbsent;
        boolean poweredDeparture;

        Unattended(GameTestHelper test, boolean ticket) {
            this.test = test;
            this.level = test.getLevel();
            this.ticket = ticket;
            start = new BlockPos(8, 120, ticket ? 4488 : 4232);
            feeder = start.above(7);
            middle = start.east(128);
            destination = start.east(236);
        }

        void run() {
            track(level, start.east(120), 128);
            for (int x = 0; x <= 240; x += 48) {
                var pos = feeder.east(x);
                level.setBlockAndUpdate(pos, state("powerdock:catenary_hanger"));
                hangers.add(pos);
            }
            test.runAtTickTime(30, () -> {
                for (int i = 1; i < hangers.size(); i++) link(test, hangers.get(i-1), hangers.get(i));
                var body = engine(level, start.east(2).above(), false);
                vehicle = body.getUniqueId();
                var bogey = (PhysicsBogeyBlockEntity) level.getBlockEntity(body.getPlot().getCenterBlock());
                test.assertTrue(!bogey.getOptions().forceLoad, "Expected the default bogey setting to be off");
                if (ticket) bogey.getOptions().forceLoad = true;
                int z = start.getZ() >> 4;
                for (int x = start.getX() >> 4; x <= (start.getX()+248)>>4; x++)
                    if (x != (feeder.getX() >> 4)) level.setChunkForced(x,z,false);
            });
            test.onEachTick(this::sample);
        }

        boolean loaded(BlockPos pos) {
            return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
        }

        void sample() {
            if (vehicle == null || test.getTick() < 100) return;
            test.assertTrue(level.getServer().getPlayerList().getPlayerCount() == 0, "A player is keeping the route loaded");
            var tickets = level.getForcedChunks();
            int feederChunk = feeder.getX() >> 4;
            for (int x = feederChunk; x <= (start.getX()+248)>>4; x++) {
                test.assertTrue(tickets.contains(ChunkPos.asLong(x, start.getZ() >> 4)) == (x == feederChunk),
                        "Unexpected forced chunk on route at " + x);
            }
            var body = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(vehicle);
            if (launch == 0) {
                if (loaded(middle) || loaded(destination)) {
                    test.assertTrue(test.getTick() < 1100, "Middle and destination did not unload before launch");
                    return;
                }
                test.assertTrue(body != null && !body.isRemoved(), "Train at the feeder unexpectedly unloaded");
                var center = body.getPlot().getCenterBlock();
                for (int pin = 0; pin < 2; pin++) {
                    lead(test, center.above(3), pin, center.west(), pin);
                }
                supply(test, feeder);
                launch = test.getTick();
                departureX = position(body).x;
                System.out.println("UNATTENDED_START bogeyTicket=" + ticket + " players=0 middleLoaded=false destinationLoaded=false");
                return;
            }
            middleLoaded |= loaded(middle);
            destinationLoaded |= loaded(destination);
            if (body == null || body.isRemoved()) bodyAbsent = true;
            else {
                var pos = position(body);
                furthest = Math.max(furthest, pos.x - departureX);
                if (!poweredDeparture && furthest > 4 && furthest < 14) {
                    var motor = (ElectricMotorBlockEntity)level.getBlockEntity(body.getPlot().getCenterBlock().west());
                    if (motor != null && Math.abs(motor.getGeneratedSpeed()) > 1) poweredDeparture = true;
                }
                if (test.getTick()-launch == 140) test.assertTrue(poweredDeparture,
                        "Train did not depart under power from the feeder: distance=" + furthest + " pos=" + pos);
                if (pos.x >= destination.getCenter().x && loaded(destination)) {
                    test.assertTrue(ticket, "Default bogey reached the destination; recheck unattended travel behavior");
                    var center = body.getPlot().getCenterBlock();
                    var bogey = (PhysicsBogeyBlockEntity)level.getBlockEntity(center);
                    var motor = (ElectricMotorBlockEntity)level.getBlockEntity(center.west());
                    var roof = (PantographBlockEntity)level.getBlockEntity(center.above(3));
                    double volts = motorVoltage(level, center);
                    test.assertTrue(poweredDeparture && bogey != null && bogey.getAxle(true).hasTrack() && roof.connected()
                            && Math.abs(motor.getGeneratedSpeed()) > 1 && Math.abs(volts) > 20, "Train reached the far end without powered rail contact");
                    System.out.printf("UNATTENDED_PASS bogeyTicket=%s distance=%.2f ticks=%d middleLoaded=%s destinationLoaded=%s rpm=%.2f motorVolts=%.2f%n",
                            ticket, furthest, test.getTick()-launch, middleLoaded, destinationLoaded, motor.getGeneratedSpeed(), volts);
                    bogey.getOptions().forceLoad = false;
                    releaseRoute(level, feeder, feeder);
                    test.succeed();
                    return;
                }
            }
            if (!ticket && test.getTick()-launch >= 2100) {
                test.assertTrue(poweredDeparture && (body == null || body.isRemoved()) && !middleLoaded && !destinationLoaded,
                        "Default bogey did not go dormant before reaching the unloaded route: distance=" + furthest);
                System.out.printf("UNATTENDED_DEFAULT_DORMANT distance=%.2f ticks=%d middleLoaded=%s destinationLoaded=%s%n",
                        furthest, test.getTick()-launch, middleLoaded, destinationLoaded);
                releaseRoute(level, feeder, feeder);
                test.succeed();
                return;
            }
            test.assertTrue(test.getTick()-launch < 2100, "Unattended train did not arrive: bogeyTicket=" + ticket
                    + " distance=" + furthest + " bodyUnloaded=" + bodyAbsent + " middleLoaded=" + middleLoaded + " destinationLoaded=" + destinationLoaded);
        }
    }

    @GameTest(template="empty", timeoutTicks=850, batch="mixed_consist")
    public static void mixedPoweredConsist(GameTestHelper test) {
        var level = test.getLevel();
        var rail = new BlockPos(24, 120, 4616);
        track(level, rail, 42);
        var west = rail.west(12).above(7);
        var east = rail.east(36).above(7);
        level.setBlockAndUpdate(west, state("powerdock:catenary_hanger"));
        level.setBlockAndUpdate(east, state("powerdock:catenary_hanger"));
        var front = new ServerSubLevel[1];
        var rear = new ServerSubLevel[1];
        var load = new ElectricWire[1];
        var drive = new ElectricWire[1];
        var tailStart = new Vec3[1];
        int[] openedAt = {0};
        test.runAtTickTime(20, () -> {
            link(test, west, east);
            supply(test, west);
            front[0] = engine(level, rail.above(), true);
            var bogey = rail.west(5).above();
            var end = bogey.east(2).above();
            level.setBlockAndUpdate(bogey, AllBlocks.SMALL_BOGEY.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
            for (var frame : List.of(bogey.above(), bogey.east().above())) level.setBlockAndUpdate(frame, Blocks.IRON_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(end, facing("simurail:automatic_coupler", Direction.EAST));
            level.setBlockAndUpdate(end.south(), facing("powerdock:rail_jumper", Direction.EAST));
            level.addFreshEntity(new SuperGlueEntity(level, new AABB(Vec3.atLowerCornerOf(bogey), Vec3.atLowerCornerOf(end.east().south(2).above()))));
            var train = SableTrainSpawner.assembleAt(level, bogey, new Vec3(1,0,0), null, "Mixed trailer");
            test.assertTrue(train != null, "Loconautics could not assemble the trailing carriage");
            rear[0] = (ServerSubLevel) SubLevelContainer.getContainer(level).getSubLevel(train.car().subLevelId());
            train.setBrakeHard(false);
            train.setBrakeHold(false);
        });
        test.runAtTickTime(90, () -> {
            var center = front[0].getPlot().getCenterBlock();
            var end = center.offset(REAR);
            var tailEnd = rear[0].getPlot().getCenterBlock().offset(2,1,0);
            var coupler = (AutomaticCoupler)level.getBlockEntity(end);
            test.assertTrue(tailEnd.equals(coupler.getCouplerPartner()), "Mixed automatic couplers did not meet: engine "
                    + front[0].logicalPose().transformPosition(end.getCenter()) + ", trailer " + rear[0].logicalPose().transformPosition(tailEnd.getCenter()));
            for (int pin = 0; pin < 2; pin++) connect(level, center.above(3), pin, end.south(), pin, .04f);
            load[0] = connect(level, tailEnd.south(), 0, tailEnd.south(), 1, 40);
            drive[0] = traction(level, center);
            tailStart[0] = position(rear[0]);
        });
        test.onEachTick(() -> {
            if (drive[0] == null || test.getTick() < 105) return;
            if (openedAt[0] > 0) {
                if (test.getTick()-openedAt[0] < 12) return;
                test.assertTrue(Math.abs(load[0].current()) < .001, "Uncoupling left the trailer powered");
                System.out.printf("MIXED_RELEASE tailAmps=%.4f%n", load[0].current());
                releaseRoute(level, rail.west(42), rail.east(42));
                test.succeed();
                return;
            }
            double travel = position(rear[0]).x - tailStart[0].x;
            test.assertTrue(Math.abs(load[0].potentialDifference()) > 20, "Trailing car lost its jumper power at " + travel);
            if (test.getTick() > 600) test.fail("Mixed consist did not roll: trailer moved " + travel + ", engine at " + position(front[0]));
            if (travel < 12) return;
            var end = front[0].getPlot().getCenterBlock().offset(REAR);
            var mate = rear[0].getPlot().getCenterBlock().offset(2,1,0);
            var coupler = (AutomaticCoupler)level.getBlockEntity(end);
            test.assertTrue(mate.equals(coupler.getCouplerPartner()) && Math.abs(drive[0].current()) > .01, "Mixed cars separated or lost traction");
            System.out.printf("MIXED_ROLL distance=%.2f tailVolts=%.2f motorAmps=%.3f%n", travel, load[0].potentialDifference(), drive[0].current());
            coupler.removeCouplerPartner();
            level.setBlockAndUpdate(end.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            openedAt[0] = (int)test.getTick();
        });
    }
}
