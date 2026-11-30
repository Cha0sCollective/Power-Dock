package org.cha0scollective.powerdock.gametest;

import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;
import org.cha0scollective.powerdock.PantographBlockEntity;
import org.cha0scollective.powerdock.gametest.WwpgBogeyGroundTest.Return;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.kinetics.motor.ElectricMotorBlockEntity;

import java.util.List;

import static org.cha0scollective.powerdock.gametest.SimurailGameTest.*;
import static org.cha0scollective.powerdock.gametest.WwpgBogeyGroundTest.*;

@GameTestHolder("powerdock_wwpg_ground")
@PrefixGameTestTemplate(false)
public final class WwpgNativeHandoffTest {
    @GameTest(template = "empty", batch = "handoff_pg", timeoutTicks = 480)
    public static void pgWireHandoff(GameTestHelper test) {
        new Journey(test, 5512, Return.PG_WIRE, false).start();
    }

    @GameTest(template = "empty", batch = "handoff_cee", timeoutTicks = 480)
    public static void ceeWireHandoff(GameTestHelper test) {
        new Journey(test, 5640, Return.CEE_SPOOL, false).start();
    }

    @GameTest(template = "empty", batch = "handoff_bonded", timeoutTicks = 480)
    public static void sharedFeederGroundHandoff(GameTestHelper test) {
        new Journey(test, 5768, Return.PG_WIRE, true).start();
    }

    private static final class Journey {
        final GameTestHelper test;
        final ServerLevel level;
        final BlockPos rail;
        final Return wire;
        final boolean sharedGround;
        ServerSubLevel car;
        int post;
        HangingWireEntity singleFeed, dualFeed, rodLead, roofFeed, roofReturn;
        double initialX;
        final Samples single = new Samples(), dual = new Samples();
        int transitionTicks, idleTicks, consecutiveIdle, longestIdle;

        Journey(GameTestHelper test, int z, Return wire, boolean sharedGround) {
            this.test = test;
            this.level = test.getLevel();
            this.rail = new BlockPos(24, 120, z);
            this.wire = wire;
            this.sharedGround = sharedGround;
        }

        void start() {
            var singleStart = rail.west(8).above(7);
            var singleEnd = rail.east(12).above(7);
            var dualStart = singleEnd.east();
            var dualEnd = rail.east(39).above(7);
            var singleSource = singleEnd.offset(-3,-4,4);
            var dualSource = dualStart.offset(3,-4,4);
            var rod = singleSource.south(4);
            track(level, rail, 44);
            for (var p : List.of(singleStart, singleEnd)) level.setBlockAndUpdate(p, state("powerdock:single_wire_hanger"));
            for (var p : List.of(dualStart, dualEnd)) level.setBlockAndUpdate(p, state("powerdock:catenary_hanger"));
            for (var p : List.of(singleSource, dualSource)) level.setBlockAndUpdate(p, state("powergrid:creative_voltage_source"));
            placeRod(level, rod);
            var blocks = placeCar(level, rail.above());
            test.runAtTickTime(18, () -> {
                link(singleStart, singleEnd);
                link(dualStart, dualEnd);
                car = assemble(level, rail.above(), blocks);
            });
            test.runAtTickTime(60, () -> {
                var bogey = car.getPlot().getCenterBlock();
                var motor = bogey.west();
                var roof = bogey.above(3);
                initialX = car.logicalPose().transformPosition(bogey.getCenter()).x;
                roofFeed = lead(test, roof, 0, motor, 0);
                roofReturn = lead(test, motor, 1, roof, 1);
                post = installNativeReturn(test, bogey, wire);
                singleFeed = lead(test, singleSource, 0, singleEnd, 0);
                rodLead = lead(test, singleSource, 1, rod, 0);
                dualFeed = lead(test, dualSource, 0, dualStart, 0);
                lead(test, dualSource, 1, dualStart, 1);
                if (sharedGround) lead(test, dualSource, 1, singleSource, 1);
                for (var p : List.of(singleSource, dualSource)) {
                    var supply = (CreativeSourceBlockEntity)level.getBlockEntity(p);
                    supply.getBehaviour(ScrollValueBehaviour.TYPE).setValue(120);
                    supply.setValue(120);
                }
            });
            test.onEachTick(() -> { if (test.getTick() > 60) measure(); });
        }

        private void link(BlockPos from, BlockPos to) {
            var first = (CatenaryHangerBlockEntity)level.getBlockEntity(from);
            test.assertTrue(first.linkTo((CatenaryHangerBlockEntity)level.getBlockEntity(to)), "Could not string " + from);
        }

        private void measure() {
            var bogey = car.getPlot().getCenterBlock();
            var motor = (ElectricMotorBlockEntity)level.getBlockEntity(bogey.west());
            var axle = (PhysicsBogeyBlockEntity)level.getBlockEntity(bogey);
            double distance = car.logicalPose().transformPosition(bogey.getCenter()).x - initialX;
            double amps = Math.abs(roofFeed.current());
            double volts = new BlockWireEndpoint(bogey.west(), 0).getNode(level).getVoltage()
                    - new BlockWireEndpoint(bogey.west(), 1).getNode(level).getVoltage();
            double ground = Math.abs(rodLead.current()), roof = Math.abs(roofReturn.current());
            boolean powered = volts > 20 && amps > .03;
            if (distance >= 9 && distance < 18) {
                transitionTicks++;
                consecutiveIdle = powered ? 0 : consecutiveIdle + 1;
                if (!powered) idleTicks++;
                longestIdle = Math.max(longestIdle, consecutiveIdle);
            }
            boolean onSingle = distance >= 2 && distance < 9;
            boolean onDual = distance >= 18 && distance < 30;
            if (onSingle || onDual) {
                double source = Math.abs((onSingle ? singleFeed : dualFeed).current());
                double other = Math.abs((onSingle ? dualFeed : singleFeed).current());
                String at = " at " + distance + " blocks, V=" + volts + " motor A=" + amps + " rod A=" + ground + " roof return A=" + roof;
                test.assertTrue(powered && axle.hasTrack() && Math.abs(axle.getSpeed()) > 1 && Math.abs(motor.getGeneratedSpeed()) > 1,
                        "Lost motor traction" + at);
                test.assertTrue(((PantographBlockEntity)level.getBlockEntity(bogey.above(3))).connected(), "Lost roof contact" + at);
                test.assertTrue(Math.abs(source - amps) < .025 && other < .01, "Unexpected supply currents " + source + "/" + other + at);
                test.assertTrue(Math.abs(ground + roof - amps) < .025, "Unaccounted return current" + at);
                if (onSingle) test.assertTrue(ground > .03 && roof < .01, "Single-wire return did not use the bogey" + at);
                if (onDual) test.assertTrue(roof > .03 && (sharedGround || ground < .01), "Unexpected double-wire return" + at);
                (onSingle ? single : dual).add(volts, amps, ground, roof, Math.abs(axle.getSpeed()));
            }
            if (distance >= 30) {
                test.assertTrue(single.count >= 5 && dual.count >= 5 && transitionTicks > 0, "Missing samples on the crossing");
                test.assertTrue(nativeReturnAttached(level, bogey, post, wire), "Bogey return wire detached during travel");
                String setup = wire + (sharedGround ? "/shared-ground" : "/isolated");
                single.report(setup, "single");
                dual.report(setup, "double");
                System.out.printf("NATIVE_HANDOFF_CROSSING setup=%s distance=%.2f transitionTicks=%d idleTicks=%d longestIdle=%d%n",
                        setup, distance, transitionTicks, idleTicks, longestIdle);
                test.succeed();
            } else if (test.getTick() >= 465) {
                test.fail("Train stopped at " + distance + " blocks, " + volts + " V, " + amps + " A");
            }
        }
    }

    private static final class Samples {
        int count;
        double volts, load, rod, roof, rpm;

        void add(double voltage, double amps, double ground, double overhead, double axleRpm) {
            count++;
            volts += voltage;
            load += amps;
            rod += ground;
            roof += overhead;
            rpm += axleRpm;
        }

        void report(String setup, String section) {
            System.out.printf("NATIVE_HANDOFF_LEG setup=%s section=%s ticks=%d meanMotorV=%.2f meanMotorA=%.3f meanRodA=%.3f meanRoofReturnA=%.3f meanAxleRPM=%.1f%n",
                    setup, section, count, volts/count, load/count, rod/count, roof/count, rpm/count);
        }
    }
}
