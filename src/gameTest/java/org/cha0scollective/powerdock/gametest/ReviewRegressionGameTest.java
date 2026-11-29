package org.cha0scollective.powerdock.gametest;

import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.cha0scollective.powerdock.ClippedLeadEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.patryk3211.powergrid.collections.ModdedBlocks;

import java.util.List;

@GameTestHolder("powerdock_tests")
@PrefixGameTestTemplate(false)
public final class ReviewRegressionGameTest {
    @GameTest(template = "empty")
    public static void spatialQueriesPreserveOrderAndIgnoreInvalidBounds(GameTestHelper test) throws ReflectiveOperationException {
        var type = Class.forName("org.cha0scollective.powerdock.SpatialBuckets");
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        var index = constructor.newInstance();
        var add = type.getDeclaredMethod("add", AABB.class, Object.class);
        var find = type.getDeclaredMethod("find", AABB.class);
        var remove = type.getDeclaredMethod("remove", add.getReturnType());
        var clear = type.getDeclaredMethod("clear");
        for (var method : List.of(add, find, remove, clear)) method.setAccessible(true);
        var local = new AABB(-2, 0, 0, 20, 1, 1);
        var large = new AABB(-1e9, -1e9, -1e9, 1e9, 1e9, 1e9);
        var invalid = new AABB(Double.NaN, 0, 0, 1, 1, 1);
        var first = add.invoke(index, local, "fine");
        add.invoke(index, new AABB(0, 0, 0, 1600, 2, 2), "coarse");
        add.invoke(index, large, "large");
        var invalidEntry = add.invoke(index, invalid, "invalid");
        var expected = List.of("fine", "coarse", "large");
        test.assertTrue(find.invoke(index, large).equals(expected) && find.invoke(index, local).equals(expected), "Missing or duplicate spatial hit");
        test.assertTrue(List.of().equals(find.invoke(index, invalid)), "Invalid query should yield no hits");
        remove.invoke(index, invalidEntry);
        clear.invoke(index);
        add.invoke(index, local, "fine");
        remove.invoke(index, first);
        test.assertTrue(find.invoke(index, local).equals(List.of("fine")), "Stale handle removed a new entry");
        test.succeed();
    }

    @GameTest(template = "empty")
    public static void hangerBreakDropsAndSavedLeadCounts(GameTestHelper test) throws CommandSyntaxException {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 6, 3));
        for (boolean creative : List.of(false, true)) {
            for (boolean raisedHead : List.of(false, true)) {
                var hanger = place(level, pos);
                var data = hanger.saveWithoutMetadata(level.registryAccess());
                var fittings = new ListTag();
                for (int i = 4; i < 134; i++) {
                    var fitting = new CompoundTag();
                    fitting.putInt("Slot", i);
                    fitting.putString("Tube", "pole");
                    fittings.add(fitting);
                }
                data.put("TubeConnectors", fittings);
                data.putInt("HeadOffset", 2);
                data.putBoolean("FeedPosts", true);
                data.putBoolean("ClippedFeed", true);
                var copper = BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire"));
                var wire = (ClippedLeadEntity) BuiltInRegistries.ENTITY_TYPE
                        .get(ResourceLocation.parse("powerdock:clipped_lead")).create(level);
                var run = new CompoundTag();
                run.putInt("Pin", 0);
                run.putInt("Count", 120);
                run.putUUID("Wire", wire.getUUID());
                var wires = new ListTag();
                wires.add(run);
                data.put("ClippedFeedWires", wires);
                hanger.loadWithComponents(data, level.registryAccess());
                test.assertTrue(hanger.saveWithoutMetadata(level.registryAccess()).getList("ClippedFeedWires", 10).equals(wires),
                        "Lost a high-cost clipped lead on reload");
                wire.setPos(net.minecraft.world.phys.Vec3.atCenterOf(pos));
                wire.setItem(copper, 120);
                wire.setEndpoint1(new BlockWireEndpoint(pos, 2));
                wire.setEndpoint2(new BlockWireEndpoint(pos, 0));
                test.assertTrue(!wire.isRemoved() && wire.getWire() != null && level.addFreshEntity(wire), "Missing PG wire");
                level.setBlockAndUpdate(pos.above(2), BlockStateParser
                        .parseForBlock(level.holderLookup(Registries.BLOCK),
                                "powerdock:catenary_hanger_head[anchor=14]", false).blockState());
                var target = raisedHead ? pos.above(2) : pos;
                var state = level.getBlockState(target);
                var player = test.makeMockPlayer(creative ? GameType.CREATIVE : GameType.SURVIVAL);
                state.onDestroyedByPlayer(level, target, player, !creative, state.getFluidState());
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4));
                int connectors = 0;
                int wireItems = 0;
                for (var drop : drops) {
                    var stack = drop.getItem();
                    test.assertTrue(stack.getCount() <= stack.getMaxStackSize(), "Oversized attachment drop");
                    if (stack.is(ModdedBlocks.WIRE_CONNECTOR.asItem())) connectors += stack.getCount();
                    if (stack.is(copper)) wireItems += stack.getCount();
                    drop.discard();
                }
                test.assertTrue(connectors == (creative ? 0 : 130) && (!creative || drops.isEmpty()), "Incorrect hanger break refunds");
                test.assertTrue(wire.isRemoved() && wireItems == (creative ? 0 : 120), "Incorrect clipped wire refund");
                test.assertTrue(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above(2)), "Orphaned head or anchor");
            }
        }
        test.succeed();
    }

    private static CatenaryHangerBlockEntity place(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:catenary_hanger")).defaultBlockState());
        return (CatenaryHangerBlockEntity) level.getBlockEntity(pos);
    }

    @GameTest(template = "empty", timeoutTicks = 90)
    public static void resizeKeepsIndependentLinesApart(GameTestHelper test) {
        var level = test.getLevel();
        var rail = new BlockPos(1024, 76, 1040);
        var chunk = new ChunkPos(rail);
        level.setChunkForced(chunk.x, chunk.z, true);
        level.setChunkForced(chunk.x + 1, chunk.z, true);
        var track = AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO);
        for (int x = 0; x < 24; x++) {
            level.setBlockAndUpdate(rail.east(x).below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(rail.east(x), track);
        }
        TrackPropagator.onRailAdded(level, rail, track);
        var left = place(level, rail.east(2).above(7));
        var right = place(level, rail.east(21).above(7));
        var inner = place(level, rail.east(5).above(7));
        var end = place(level, rail.east(17).above(7));
        test.runAtTickTime(30, () -> {
            test.assertTrue(left.adjust(true) && right.adjust(true), "Could not raise separate line");
            test.assertTrue(left.linkTo(right) && inner.linkTo(end), "Expected two separate spans on the same track at different heights");
            var previousHead = inner.headPosition();
            var previousEnds = inner.overheadWireEnds();
            test.assertFalse(inner.adjust(true), "Allowed resize into a separate line");
            test.assertTrue(inner.height() == 7 && inner.headPosition().equals(previousHead)
                    && inner.overheadWireEnds().equals(previousEnds) && inner.linkedTo(end.getBlockPos()), "Rejected edit changed the layout");
            test.assertTrue(left.adjust(true), "Legal height edit rejected");
            level.setChunkForced(chunk.x, chunk.z, false);
            level.setChunkForced(chunk.x + 1, chunk.z, false);
            test.succeed();
        });
    }
}
