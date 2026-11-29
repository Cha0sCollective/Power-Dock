package org.cha0scollective.powerdock.gametest;

import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.resistor.ResistorBlockEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.BaseWireEntity;
import org.joml.Vector3d;
import java.util.UUID;

@GameTestHolder("powerdock_tests")
@PrefixGameTestTemplate(false)
public final class SwivelSlipRingTest {
    @GameTest(template = "empty", timeoutTicks = 180)
    public static void conductsThroughTheAssembledBearing(GameTestHelper test) {
        ServerLevel level = test.getLevel();
        var axis = Direction.EAST;
        var pos = new BlockPos(40, 168, 40);
        level.setChunkForced(2, 2, true);
        level.getChunk(2, 2);
        var source = pos.west(3).north(2);
        var face = block("simulated:swivel_bearing").setValue(BlockStateProperties.FACING, axis);
        level.setBlockAndUpdate(pos, face);
        level.setBlockAndUpdate(pos.west(), block("create:shaft").setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        level.setBlockAndUpdate(pos.east(), block("minecraft:iron_block"));
        level.setBlockAndUpdate(pos.west(2), block("create:creative_motor").setValue(BlockStateProperties.FACING, axis));
        level.setBlockAndUpdate(source, block("powergrid:creative_voltage_source"));
        var voltage = (CreativeSourceBlockEntity) level.getBlockEntity(source);
        voltage.getBehaviour(ScrollValueBehaviour.TYPE).setValue(24);
        var bearing = (SwivelBearingBlockEntity) level.getBlockEntity(pos);
        bearing.getBehaviour(ScrollValueBehaviour.TYPE).setValue(SwivelBearingBlockEntity.LockingSetting.UNLOCKED_ALWAYS.ordinal());
        var player = test.makeMockPlayer(GameType.CREATIVE);
        var kit = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powerdock:slip_ring")));
        player.setItemInHand(InteractionHand.MAIN_HAND, kit);
        var install = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
        test.assertTrue(kit.getItem().onItemUseFirst(kit, install).consumesAction(), "Could not retrofit occupied bearing");
        test.assertTrue(level.getBlockEntity(pos) == bearing && level.getBlockState(pos.west()).is(block("create:shaft").getBlock())
                && level.getBlockState(pos.east()).is(block("minecraft:iron_block").getBlock()), "Kit replaced the bearing or an end block");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(
                ResourceLocation.parse("powergrid:insulated_copper_wire")), 64));
        test.runAtTickTime(15, bearing::assemble);
        test.runAtTickTime(30, () -> {
            test.assertTrue(bearing.isAssembled() && bearing.getPlatePos() != null, "Bearing did not assemble");
            var shaft = (com.simibubi.create.content.kinetics.base.KineticBlockEntity)level.getBlockEntity(pos.west());
            test.assertTrue(shaft.getSpeed() != 0 && bearing.getSpeed() == shaft.getSpeed(), "Native shaft drive did not reach the bearing");
            var rotor = bearing.getPlatePos();
            test.assertTrue(level.getBlockState(rotor.east()).is(block("minecraft:iron_block").getBlock()),
                    "The iron block did not assemble directly against the moving face");
            for (var end : new BlockPos[]{pos, rotor}) {
                var electrical = IElectric.getAt(level, end);
                var state = level.getBlockState(end);
                var bare = state.setValue(org.cha0scollective.powerdock.SwivelSlipRing.INSTALLED, false);
                test.assertTrue(!net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
                        bare.getCollisionShape(level, end), state.getCollisionShape(level, end),
                        net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME), "Kit changed native bearing collision");
                test.assertTrue(electrical.terminalCount() == 2, "Missing posts on " + end);
                for (var dir : Direction.values()) {
                    var facing = state.setValue(BlockStateProperties.FACING, dir);
                    for (int pin = 0; pin < 2; pin++)
                        test.assertTrue(electrical.terminalIndexAt(facing, electrical.terminal(facing, pin).getOrigin()) == pin,
                                "Post lookup disagrees with terminal origin facing " + dir);
                }
            }
            var load = rotor.east().above();
            level.setBlockAndUpdate(load, block("powergrid:creative_resistor"));
            ((ResistorBlockEntity)level.getBlockEntity(load)).setValue(20);
        });
        test.runAtTickTime(40, () -> {
            var rotor = bearing.getPlatePos();
            for (int pin = 0; pin < 2; pin++) {
                wire(test, player, source, pos, pin);
                wire(test, player, rotor, rotor.east().above(), pin);
            }
        });
        var previousUp = new Vector3d();
        var travel = new double[1];
        for (int tick = 55; tick <= 120; tick++) {
            test.runAtTickTime(tick, () -> {
                var container = SubLevelContainer.getContainer(level);
                var rotor = (ServerSubLevel)container.getSubLevel(bearing.getSubLevelID());
                var pipeline = container.physicsSystem().getPipeline();
                var up = rotor.logicalPose().orientation().transform(new Vector3d(0, 1, 0));
                if (previousUp.lengthSquared() != 0)
                    travel[0] += Math.atan2(previousUp.cross(up, new Vector3d()).x, previousUp.dot(up));
                previousUp.set(up);
                double loadVoltage = volts(level, bearing.getPlatePos().east().above());
                test.assertTrue(Math.abs(loadVoltage) > 20 && Math.signum(loadVoltage) == Math.signum(volts(level, source)),
                        "Rotating load lost power or polarity");
                pipeline.wakeUp(rotor);
                double omega = pipeline.getAngularVelocity(rotor, new Vector3d()).x;
                pipeline.addLinearAndAngularVelocity(rotor, new Vector3d(), new Vector3d(5 - omega, 0, 0));
            });
        }
        test.runAtTickTime(122, () -> {
            double degrees = Math.toDegrees(Math.abs(travel[0]));
            test.assertTrue(degrees > 360, "Rotor turned only " + degrees + " degrees under load");
            com.mojang.logging.LogUtils.getLogger().info("Swivel turned {} degrees under continuous load", degrees);
        });
        var loadPosition = new BlockPos[1];
        var detachedRotor = new UUID[1];
        test.runAtTickTime(125, () -> {
            var load = bearing.getPlatePos().east().above();
            double supply = volts(level, source), received = volts(level, load);
            test.assertTrue(Math.abs(received) > 20 && Math.signum(received) == Math.signum(supply),
                    "Expected signed supply at rotating load, source=" + supply + ", load=" + received);
            com.mojang.logging.LogUtils.getLogger().info("Slip ring measured {} V across 20 ohms on the rotor", received);
            loadPosition[0] = load;
            detachedRotor[0] = bearing.getSubLevelID();
            level.removeBlock(pos, false);
        });
        test.runAtTickTime(145, () -> {
            test.assertTrue(Math.abs(volts(level, loadPosition[0])) < .1, "Removing the bearing left the load powered");
            var container = SubLevelContainer.getContainer(level);
            var rotor = container.getSubLevel(detachedRotor[0]);
            if (rotor != null) container.removeSubLevel(rotor, SubLevelRemovalReason.REMOVED);
            level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, false);
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void retainsKitThroughOrdinaryDisassembly(GameTestHelper test) {
        var level = test.getLevel();
        var pos = new BlockPos(104, 168, 104);
        level.setChunkForced(6, 6, true);
        level.getChunk(6, 6);
        var face = block("simulated:swivel_bearing").setValue(BlockStateProperties.FACING, Direction.UP);
        level.setBlockAndUpdate(pos, face);
        level.setBlockAndUpdate(pos.above(), block("minecraft:iron_block"));
        level.setBlockAndUpdate(pos.below(), block("create:shaft").setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        var bearing = (SwivelBearingBlockEntity) level.getBlockEntity(pos);
        var kit = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powerdock:slip_ring")));
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, kit);
        var tap = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(pos.getCenter(), Direction.EAST, pos, false));
        test.assertTrue(((IElectric)bearing).terminalCount() == 0, "Bare bearing offered PG contacts");
        test.assertTrue(kit.getItem().onItemUseFirst(kit, tap).consumesAction() && kit.isEmpty(),
                "Fitting the pair should use exactly one kit");
        test.runAtTickTime(10, bearing::assemble);
        test.runAtTickTime(30, () -> {
            test.assertTrue(bearing.isAssembled(), "Native assembly failed");
            bearing.disassemble();
        });
        test.runAtTickTime(50, () -> {
            test.assertTrue(!bearing.isAssembled() && level.getBlockState(pos.above()).is(block("minecraft:iron_block").getBlock()),
                    "Native disassembly did not restore the attached block");
            test.assertTrue(level.getBlockState(pos.below()).is(block("create:shaft").getBlock())
                    && IElectric.getAt(level, pos).terminalCount() == 4, "Disassembly lost the shaft or fitted kit");
            bearing.assemble();
        });
        test.runAtTickTime(70, () -> {
            test.assertTrue(bearing.isAssembled() && IElectric.getAt(level, bearing.getPlatePos()).terminalCount() == 2,
                    "Reassembled plate lost the rotating posts");
            bearing.disassemble();
            level.setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, false);
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void prewiredPostsFollowTheMovingFace(GameTestHelper test) {
        var level = test.getLevel();
        var body = new BlockPos(136, 168, 136);
        var chunk = new ChunkPos(body);
        level.setChunkForced(chunk.x, chunk.z, true);
        level.getChunk(chunk.x, chunk.z);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(level.isPositionEntityTicking(body)
                        && level.areEntitiesLoaded(chunk.toLong()), "Waiting for the prewired bearing chunk"))
                .thenExecute(() -> checkPrewiringCycle(test, body));
    }

    private static void checkPrewiringCycle(GameTestHelper test, BlockPos body) {
        var level = test.getLevel();
        var source = body.west(2).north(2);
        var load = body.east();
        level.setBlockAndUpdate(body, block("simulated:swivel_bearing").setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(load, block("powergrid:creative_resistor"));
        level.setBlockAndUpdate(source, block("powergrid:creative_voltage_source"));
        ((CreativeSourceBlockEntity)level.getBlockEntity(source)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(24);
        // The creative resistor saves its dial position. Step 37 is 20 ohms.
        ((ResistorBlockEntity)level.getBlockEntity(load)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(37);
        var bearing = (SwivelBearingBlockEntity)level.getBlockEntity(body);
        var player = test.makeMockPlayer(GameType.CREATIVE);
        player.setPos(body.south(2).getBottomCenter());
        var kit = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powerdock:slip_ring")));
        player.setItemInHand(InteractionHand.MAIN_HAND, kit);
        var click = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(body.getCenter(), Direction.UP, body, false));
        test.assertTrue(kit.getItem().onItemUseFirst(kit, click).consumesAction(), "Kit failed before assembly");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(
                ResourceLocation.parse("powergrid:insulated_copper_wire")), 64));
        var ids = new UUID[4];
        test.runAfterDelay(8, () -> {
            var device = IElectric.getAt(level, body);
            test.assertTrue(device.terminalCount() == 4, "Expected four selectable posts before assembly");
            for (var facing : Direction.values()) {
                var state = bearing.getBlockState().setValue(BlockStateProperties.FACING, facing);
                for (int pin = 0; pin < 4; pin++)
                    test.assertTrue(device.terminalIndexAt(state, device.terminal(state, pin).getOrigin()) == pin,
                            "Preassembly post " + pin + " cannot be selected facing " + facing);
            }
            wire(test, player, source, body, 0);
            wire(test, player, source, body, 1);
            wire(test, player, body, 2, load, 0);
            wire(test, player, load, 1, body, 3);
        });
        test.runAfterDelay(22, () -> {
            var circuit = IElectric.getAt(level, body).getBehaviour(level, body, bearing.getBlockState());
            for (int pin = 0; pin < 4; pin++) {
                var wires = circuit.getConnections().get(new BlockWireEndpoint(body, pin));
                test.assertTrue(wires != null && wires.size() == 1, "Expected a single wire on post " + pin);
                ids[pin] = wires.iterator().next().getUUID();
            }
            checkPrewiredLoad(test, body, source, body, 2, ids);
            bearing.assemble();
        });
        test.runAfterDelay(42, () -> {
            test.assertTrue(bearing.isAssembled(), "Prewired structure did not assemble");
            checkPrewiredLoad(test, body, source, bearing.getPlatePos(), 0, ids);
            bearing.disassemble();
        });
        test.runAfterDelay(64, () -> {
            test.assertTrue(!bearing.isAssembled(), "Prewired structure did not disassemble");
            checkPrewiredLoad(test, body, source, body, 2, ids);
            bearing.assemble();
            bearing.getBehaviour(ScrollValueBehaviour.TYPE).setValue(SwivelBearingBlockEntity.LockingSetting.UNLOCKED_ALWAYS.ordinal());
        });
        var previous = new Vector3d();
        var angle = new double[1];
        for (int tick = 80; tick <= 144; tick++) {
            test.runAfterDelay(tick, () -> {
                checkPrewiredLoad(test, body, source, bearing.getPlatePos(), 0, ids);
                var container = SubLevelContainer.getContainer(level);
                var rotor = (ServerSubLevel)container.getSubLevel(bearing.getSubLevelID());
                var up = rotor.logicalPose().orientation().transform(new Vector3d(0, 1, 0));
                if (previous.lengthSquared() > 0)
                    angle[0] += Math.atan2(previous.cross(up, new Vector3d()).x, previous.dot(up));
                previous.set(up);
                var pipeline = container.physicsSystem().getPipeline();
                pipeline.wakeUp(rotor);
                var omega = pipeline.getAngularVelocity(rotor, new Vector3d()).x;
                pipeline.addLinearAndAngularVelocity(rotor, new Vector3d(), new Vector3d(5 - omega, 0, 0));
            });
        }
        test.runAfterDelay(145, () -> {
            var degrees = Math.toDegrees(Math.abs(angle[0]));
            test.assertTrue(degrees > 360, "Expected more than one turn on the prewired bearing, measured " + degrees);
            com.mojang.logging.LogUtils.getLogger().info("Prewired swivel retained four PG wires, load {} V after {} degrees",
                    volts(level, bearing.getPlatePos().east()), degrees);
            bearing.disassemble();
        });
        test.runAfterDelay(170, () -> {
            checkPrewiredLoad(test, body, source, body, 2, ids);
            var chunk = new ChunkPos(body);
            level.setChunkForced(chunk.x, chunk.z, false);
            test.succeed();
        });
    }

    private static void checkPrewiredLoad(GameTestHelper test, BlockPos body, BlockPos source,
                                          BlockPos moving, int movingPin, UUID[] ids) {
        var level = test.getLevel();
        for (int pin = 0; pin < 2; pin++) {
            checkWire(test, ids[pin], new BlockWireEndpoint(source, pin), new BlockWireEndpoint(body, pin));
            checkWire(test, ids[2 + pin], new BlockWireEndpoint(moving, movingPin + pin),
                    new BlockWireEndpoint(moving.east(), pin));
        }
        var resistor = (ResistorBlockEntity)level.getBlockEntity(moving.east());
        test.assertTrue(resistor != null && Math.abs(resistor.getValue() - 20) < .001, "Load did not retain its 20-ohm setting");
        double voltage = volts(level, moving.east());
        test.assertTrue(Math.abs(voltage) > 23 && Math.signum(voltage) == Math.signum(volts(level, source)),
                "Prewired load lost voltage or polarity, measured " + voltage + " V at " + moving
                        + ", supply " + volts(level, source) + " V, tick " + test.getTick());
    }

    private static void checkWire(GameTestHelper test, UUID id, BlockWireEndpoint a, BlockWireEndpoint b) {
        var level = test.getLevel();
        var connections = IElectric.getAt(level, a.getPos()).getBehaviour(level, a.getPos(),
                level.getBlockState(a.getPos())).getConnections().get(a);
        test.assertTrue(connections != null && connections.size() == 1, "Expected one PG wire on " + a);
        BaseWireEntity wire = connections.iterator().next();
        test.assertTrue(id.equals(wire.getUUID()) && !wire.isRemoved() &&
                        (a.equals(wire.getEndpoint1()) && b.equals(wire.getEndpoint2())
                        || b.equals(wire.getEndpoint1()) && a.equals(wire.getEndpoint2())),
                "Wire " + id + " should still connect " + a + " to " + b + ", found "
                        + wire.getUUID() + " from " + wire.getEndpoint1() + " to " + wire.getEndpoint2());
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(name)).defaultBlockState();
    }

    private static void wire(GameTestHelper test, Player player, BlockPos a, BlockPos b, int pin) {
        wire(test, player, a, pin, b, pin);
    }

    private static void wire(GameTestHelper test, Player player, BlockPos a, int firstPin, BlockPos b, int secondPin) {
        for (BlockPos end : new BlockPos[]{a, b}) {
            int pin = end.equals(a) ? firstPin : secondPin;
            var level = test.getLevel();
            var state = level.getBlockState(end);
            var device = IElectric.getAt(level, end);
            var hit = device.terminal(state, pin).getOrigin().add(end.getX(), end.getY(), end.getZ());
            var context = new UseOnContext(player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(hit, Direction.UP, end, false));
            test.assertTrue(device.onWire(state, context).consumesAction(), "PG rejected post " + pin + " on " + end);
        }
    }

    private static double volts(ServerLevel level, BlockPos pos) {
        return new BlockWireEndpoint(pos, 0).getNode(level).getVoltage()
                - new BlockWireEndpoint(pos, 1).getNode(level).getVoltage();
    }
}
