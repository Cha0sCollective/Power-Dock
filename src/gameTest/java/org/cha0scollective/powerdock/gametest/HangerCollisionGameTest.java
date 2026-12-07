package org.cha0scollective.powerdock.gametest;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.commands.arguments.EntityAnchorArgument;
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
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;

import java.util.List;

@GameTestHolder("powerdock_tests")
@PrefixGameTestTemplate(false)
public final class HangerCollisionGameTest {
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void collisionFollowsHangerHeight(GameTestHelper test) {
        var level = test.getLevel();
        level.setChunkForced(48, 48, true);
        var twin = place(test, new BlockPos(776, 80, 772), "catenary_hanger");
        var single = place(test, new BlockPos(776, 80, 778), "single_wire_hanger");
        var anchor = twin.getBlockPos();
        var container = SubLevelContainer.getContainer(level);
        var original = drop(level, anchor.above(2));
        // A real Sable body falling through the vacated cell catches state-baked terrain
        // collisions that a player raycast or a live block entity lookup would miss.
        // Sample before the cube can tip off the feeder's asymmetric terminals.
        test.runAtTickTime(20, () -> {
            double start = centerY(original);
            test.assertTrue(start > anchor.getY() && start < anchor.getY() + 2,
                    "Control body missed the hanger before adjustment at Y=" + start);
            container.removeSubLevel(original, SubLevelRemovalReason.REMOVED);
            for (var hanger : List.of(twin, single)) {
                for (int i = 0; i < 4; i++) test.assertTrue(hanger.adjust(true), "Could not raise hanger");
                test.assertTrue(hanger.headPosition().equals(hanger.getBlockPos().above(4)), "Head did not rise four blocks");
            }
            var through = drop(level, anchor.above(2));
            var onto = drop(level, twin.headPosition().above(2));
            test.runAfterDelay(20, () -> {
                double lower = centerY(through), upper = centerY(onto);
                LogUtils.getLogger().info("Hanger collision at Y={} raised to {}. Body center before move {}, below head {}, above head {}",
                        anchor.getY(), twin.headPosition().getY(), start, lower, upper);
                test.assertTrue(lower < anchor.getY() - 1, "Sable body stopped in the old hanger cell at Y=" + lower);
                test.assertTrue(upper > twin.headPosition().getY() && upper < twin.headPosition().getY() + 2,
                        "Sable body missed the raised head at Y=" + upper);
                container.removeSubLevel(through, SubLevelRemovalReason.REMOVED);
                container.removeSubLevel(onto, SubLevelRemovalReason.REMOVED);
                for (var hanger : List.of(twin, single)) checkEdits(test, hanger);
                level.setChunkForced(48, 48, false);
                test.succeed();
            });
        });
    }

    private static CatenaryHangerBlockEntity place(GameTestHelper test, BlockPos rail, String itemId) {
        var level = test.getLevel();
        var track = AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO);
        for (int i = -4; i <= 4; i++) {
            level.setBlockAndUpdate(rail.east(i).below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(rail.east(i), track);
        }
        TrackPropagator.onRailAdded(level, rail, track);
        return placeOverTrack(test, rail, itemId);
    }

    static CatenaryHangerBlockEntity placeOverTrack(GameTestHelper test, BlockPos rail, String itemId) {
        var level = test.getLevel();
        var player = test.makeMockPlayer(GameType.CREATIVE);
        var target = Vec3.atBottomCenterOf(rail);
        player.setPos(target.add(0, 0, 2));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
        var item = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("powerdock", itemId)));
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        var hit = new BlockHitResult(target, Direction.UP, rail, false);
        test.assertTrue(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "Placement failed");
        var hanger = (CatenaryHangerBlockEntity) level.getBlockEntity(rail.above(4));
        test.assertTrue(hanger != null && hanger.headPosition().equals(rail.above(4)), "Missing initial head");
        checkCell(test, hanger.headPosition(), true);
        return hanger;
    }

    private static ServerSubLevel drop(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        return SubLevelAssemblyHelper.assembleBlocks(level, pos, List.of(pos), new BoundingBox3i(pos, pos));
    }

    private static double centerY(ServerSubLevel body) {
        return body.logicalPose().transformPosition(body.getPlot().getCenterBlock().getCenter()).y;
    }

    private static void checkEdits(GameTestHelper test, CatenaryHangerBlockEntity hanger) {
        var level = test.getLevel();
        var anchor = hanger.getBlockPos();
        var head = hanger.headPosition();
        checkCell(test, anchor, false);
        checkCell(test, head, true);
        level.setBlockAndUpdate(head.above(), Blocks.STONE.defaultBlockState());
        test.assertTrue(!hanger.adjust(true) && head.equals(hanger.headPosition()), "Occupied move was accepted");
        checkCell(test, anchor, false);
        checkCell(test, head, true);
        level.removeBlock(head.above(), false);

        // Older saves kept the default anchor state even when the head had moved.
        var oldState = hanger.getBlockState();
        var raised = (BooleanProperty) oldState.getBlock().getStateDefinition().getProperty("raised");
        level.setBlockAndUpdate(anchor, oldState.setValue(raised, false));
        hanger.initialize();
        checkCell(test, anchor, false);
        for (int expectedHeight : new int[]{9, 10, 11, 12, 4}) {
            var previous = hanger.headPosition();
            test.assertTrue(hanger.adjust(true) && hanger.height() == expectedHeight,
                    "Could not change hanger height to " + expectedHeight);
            checkCell(test, previous, false);
            checkCell(test, hanger.headPosition(), true);
        }
        test.assertTrue(hanger.headPosition().equals(anchor), "Head did not return to original height");
    }

    private static void checkCell(GameTestHelper test, BlockPos pos, boolean occupied) {
        var level = test.getLevel();
        var state = level.getBlockState(pos);
        test.assertTrue(state.getShape(level, pos).isEmpty() != occupied, "Wrong selection outline at " + pos);
        test.assertTrue(state.getCollisionShape(level, pos).isEmpty() != occupied, "Wrong player collision at " + pos);
        test.assertTrue(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() != occupied,
                "Wrong collision without block entity data at " + pos);
    }
}
