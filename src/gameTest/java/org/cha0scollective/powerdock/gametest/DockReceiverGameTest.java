package org.cha0scollective.powerdock.gametest;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;

@GameTestHolder("powerdock_tests")
@PrefixGameTestTemplate(false)
public final class DockReceiverGameTest {
    @GameTest(template = "empty", timeoutTicks = 220)
    public static void powerDockRedstoneLink(GameTestHelper test) {
        // DockingGameTest and PinDockGameTest release the chunk tickets at z=0 mid-batch.
        docking(test, "power_dock", new BlockPos(68, 110, 152), Items.COPPER_INGOT, false);
    }

    @GameTest(template = "empty", timeoutTicks = 220)
    public static void pinDockRedstoneLink(GameTestHelper test) {
        docking(test, "pin_dock", new BlockPos(100, 110, 152), Items.IRON_INGOT, false);
    }

    @GameTest(template = "empty", timeoutTicks = 220)
    public static void powerDockButtonToggles(GameTestHelper test) {
        docking(test, "power_dock", new BlockPos(68, 110, 40), Items.QUARTZ, true);
    }

    @GameTest(template = "empty", timeoutTicks = 220)
    public static void pinDockButtonToggles(GameTestHelper test) {
        docking(test, "pin_dock", new BlockPos(100, 110, 40), Items.LAPIS_LAZULI, true);
    }

    @GameTest(template = "empty", timeoutTicks = 110)
    public static void heldTransmitterReloadsAfterReceiver(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var tx = pos.south(2);
        var switchPos = tx.east();
        var dock = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:pin_dock")).defaultBlockState();
        level.setBlockAndUpdate(pos, dock);
        level.setBlockAndUpdate(tx.below(), Blocks.STONE.defaultBlockState());
        placeTransmitter(level, tx);
        var editor = new Editor(level);
        bind(test, editor, pos, Items.EMERALD);
        var menu = editor.open(pos, pos.getCenter());
        test.assertTrue(menu.clickMenuButton(editor, 2) && menu.clickMenuButton(editor, 0), "Could not select Toggle");
        test.runAtTickTime(8, () -> tune(level, tx, Items.EMERALD, Items.REDSTONE));
        test.runAtTickTime(12, () -> level.setBlockAndUpdate(switchPos, Blocks.REDSTONE_BLOCK.defaultBlockState()));
        test.runAtTickTime(20, () -> {
            var receiverData = saved(level, pos);
            test.assertTrue(receiverData.getBoolean("ReceiverLatched"), "Control pulse did not arm dock");
            var transmitterData = saved(level, tx);
            var transmitterState = level.getBlockState(tx);
            level.removeBlock(pos, false);
            level.removeBlock(tx, false);
            level.setBlockAndUpdate(pos, dock);
            level.getBlockEntity(pos).loadWithComponents(receiverData, level.registryAccess());
            test.runAfterDelay(12, () -> {
                level.setBlockAndUpdate(tx, transmitterState);
                level.getBlockEntity(tx).loadWithComponents(transmitterData, level.registryAccess());
            });
        });
        test.runAtTickTime(46, () -> {
            var link = BlockEntityBehaviour.get(level, tx, LinkBehaviour.TYPE);
            test.assertTrue(link != null && link.getTransmittedStrength() > 0, "Restored transmitter is not live");
            test.assertTrue(saved(level, pos).getBoolean("ReceiverLatched"), "Loading the transmitter replayed a held pulse");
            level.removeBlock(switchPos, false);
        });
        test.runAtTickTime(55, () -> level.setBlockAndUpdate(switchPos, Blocks.REDSTONE_BLOCK.defaultBlockState()));
        test.runAtTickTime(56, () -> level.removeBlock(switchPos, false));
        test.runAtTickTime(64, () -> {
            test.assertFalse(saved(level, pos).getBoolean("ReceiverLatched"), "Missed a one-tick pulse after reload");
            level.setBlockAndUpdate(switchPos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        test.runAtTickTime(72, () -> {
            test.assertTrue(saved(level, pos).getBoolean("ReceiverLatched"), "Could not re-arm after a short pulse");
            var clear = editor.open(pos, pos.getCenter());
            test.assertTrue(clear.clickMenuButton(editor, 1) && clear.clickMenuButton(editor, 0), "Could not clear binding");
            test.assertFalse(saved(level, pos).getBoolean("ReceiverLatched"), "Clearing the frequency kept the latch armed");
            for (var block : List.of(switchPos, tx, pos)) level.removeBlock(block, false);
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void pantographKeepsManualOverride(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var tx = pos.south(2);
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:pantograph")).defaultBlockState());
        level.setBlockAndUpdate(tx.below(), Blocks.STONE.defaultBlockState());
        placeTransmitter(level, tx);
        var editor = new Editor(level);
        bind(test, editor, pos, Items.GOLD_INGOT);
        test.assertFalse(editor.open(pos, pos.getCenter()).clickMenuButton(editor, 2), "Pantograph accepted a dock-only mode");
        test.runAtTickTime(8, () -> {
            tune(level, tx, Items.GOLD_INGOT, Items.REDSTONE);
            level.setBlockAndUpdate(tx.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        test.runAtTickTime(18, () -> {
            test.assertTrue(raised(level, pos), "Powered link did not raise the pantograph");
            editor.setShiftKeyDown(false);
            level.getBlockState(pos).useWithoutItem(level, editor, hit(pos));
        });
        test.runAtTickTime(28, () -> {
            test.assertFalse(raised(level, pos), "A steady link overrode the manual toggle");
            level.removeBlock(tx.east(), false);
        });
        test.runAtTickTime(38, () -> level.setBlockAndUpdate(tx.east(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
        test.runAtTickTime(48, () -> {
            test.assertTrue(raised(level, pos), "The pantograph did not respond to a new rising edge");
            level.removeBlock(tx.east(), false);
            level.removeBlock(tx, false);
            level.removeBlock(pos, false);
            test.succeed();
        });
    }

    private static boolean raised(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getValue((BooleanProperty)
                state.getBlock().getStateDefinition().getProperty("raised"));
    }

    private static void docking(GameTestHelper test, String device, BlockPos station, Item first, boolean toggle) {
        var level = test.getLevel();
        var chunk = new ChunkPos(station);
        level.setChunkForced(chunk.x, chunk.z, true);
        var ship = station.east(2);
        var tx = station.south(4);
        for (var pos : BlockPos.betweenClosed(station.offset(-1, -1, -1), station.offset(5, -1, 5))) {
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        }
        var dock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("powerdock", device));
        level.setBlockAndUpdate(station, dock.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(ship, dock.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
        placeTransmitter(level, tx);
        var editor = new Editor(level);
        test.assertTrue(level.getBlockState(station).useWithoutItem(level, editor, hit(station)) == InteractionResult.PASS,
                "Plain right-click claimed the dock");
        bind(test, editor, station, first);
        bind(test, editor, ship, first);
        if (toggle) {
            for (var pos : List.of(station, ship)) {
                selectToggle(test, editor, pos);
            }
        }
        var body = SubLevelAssemblyHelper.assembleBlocks(level, ship, List.of(ship), new BoundingBox3i(ship, ship));
        var aboard = body.getPlot().getCenterBlock();

        if (toggle) {
            checkPulses(test, editor, first, tx, station, aboard);
            return;
        }
        test.runAtTickTime(8, () -> {
            var menu = editor.open(aboard, body.logicalPose().transformPosition(aboard.getCenter()));
            test.assertTrue(menu.stillValid(editor) && menu.getSlot(0).getItem().is(first)
                    && menu.getSlot(1).getItem().is(Items.REDSTONE), "Lost receiver binding or reach on assembly");
            tune(level, tx, Items.REDSTONE, first);
            level.setBlockAndUpdate(tx.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        test.runAtTickTime(24, () -> {
            test.assertFalse(connected(level, station), "Reversed frequencies armed the dock");
            tune(level, tx, first, Items.REDSTONE);
        });
        test.runAtTickTime(78, () -> {
            test.assertTrue(connected(level, station) && connected(level, aboard), "Matching link did not close both docks");
            level.setBlockAndUpdate(station.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            level.removeBlock(tx.east(), false);
        });
        test.runAtTickTime(86, () -> {
            test.assertFalse(connected(level, station) || connected(level, aboard), "Ship receiver did not release the pair");
            level.setBlockAndUpdate(tx.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        test.runAtTickTime(134, () -> {
            test.assertTrue(connected(level, station), "Restoring the link did not reconnect");
            var menu = editor.open(station, station.getCenter());
            test.assertTrue(menu.clickMenuButton(editor, 1) && menu.clickMenuButton(editor, 0), "Could not clear receiver");
        });
        test.runAtTickTime(142, () -> {
            test.assertTrue(connected(level, station), "Clearing the receiver overrode direct redstone");
            level.removeBlock(station.west(), false);
            test.assertFalse(connected(level, station), "Cleared station kept listening or ignored wired release");
        });
        test.runAtTickTime(172, () -> {
            test.assertFalse(connected(level, station), "Dock re-armed on its cleared frequency");
            level.removeBlock(tx.east(), false);
            level.removeBlock(tx, false);
            level.removeBlock(aboard, false);
            level.removeBlock(station, false);
            finishAfterShipRemoval(test, chunk);
        });
    }

    private static void checkPulses(GameTestHelper test, Editor editor, Item first, BlockPos tx, BlockPos station, BlockPos aboard) {
        var level = test.getLevel();
        var button = tx.east();
        level.setBlockAndUpdate(button, Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        test.runAtTickTime(8, () -> {
            test.assertTrue(saved(level, aboard).getBoolean("ReceiverToggle"), "Assembly lost toggle mode");
            tune(level, tx, first, Items.REDSTONE);
        });
        test.runAtTickTime(12, () -> press(level, editor, button));
        test.runAtTickTime(64, () -> {
            test.assertFalse(level.getBlockState(button).getValue(BlockStateProperties.POWERED), "Button stayed down");
            test.assertTrue(connected(level, station) && connected(level, aboard), "First press did not keep the pair docked");
            press(level, editor, button);
        });
        test.runAtTickTime(72, () -> {
            test.assertFalse(connected(level, station) || connected(level, aboard), "Second press did not release the pair");
            test.assertFalse(saved(level, station).getBoolean("ReceiverLatched"), "Held button toggled more than once");
        });
        test.runAtTickTime(98, () -> press(level, editor, button));
        test.runAtTickTime(105, () -> {
            var snapshot = saved(level, station);
            test.assertTrue(snapshot.getBoolean("ReceiverLatched"), "Third press did not re-arm the station");
            var state = level.getBlockState(station);
            var replacement = state.getBlock().defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST);
            level.removeBlock(station, false);
            level.setBlockAndUpdate(station, replacement);
            level.getBlockEntity(station).loadWithComponents(snapshot, level.registryAccess());
            var menu = editor.open(station, station.getCenter());
            test.assertTrue(menu.clickMenuButton(editor, 0), "Could not reapply the saved configuration");
        });
        test.runAtTickTime(160, () -> {
            test.assertTrue(saved(level, station).getBoolean("ReceiverLatched") && connected(level, station),
                    "Reloading under a held pulse lost the latch or replayed the pulse");
            var menu = editor.open(station, station.getCenter());
            test.assertTrue(menu.clickMenuButton(editor, 2) && menu.clickMenuButton(editor, 0),
                    "Could not switch back to Steady");
        });
        test.runAtTickTime(169, () -> {
            test.assertFalse(connected(level, station), "Steady kept the latch when the transmitter was off");
            press(level, editor, button);
        });
        test.runAtTickTime(175, () -> {
            var menu = editor.open(station, station.getCenter());
            test.assertTrue(menu.clickMenuButton(editor, 2) && menu.clickMenuButton(editor, 0),
                    "Could not configure Toggle on a powered channel");
        });
        test.runAtTickTime(195, () -> {
            test.assertFalse(saved(level, station).getBoolean("ReceiverLatched"),
                    "Selecting Toggle on a powered channel counted as a press");
            for (var pos : List.of(button, tx, aboard, station)) level.removeBlock(pos, false);
            finishAfterShipRemoval(test, new ChunkPos(station));
        });
    }

    private static void finishAfterShipRemoval(GameTestHelper test, ChunkPos chunk) {
        // Sable retires the one-block ship after the tick that removes its last block.
        test.runAfterDelay(10, () -> {
            test.getLevel().setChunkForced(chunk.x, chunk.z, false);
            test.succeed();
        });
    }

    private static CompoundTag saved(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos).saveWithoutMetadata(level.registryAccess());
    }

    private static void press(ServerLevel level, Editor editor, BlockPos button) {
        level.getBlockState(button).useWithoutItem(level, editor, hit(button));
    }

    static void bind(GameTestHelper test, BlockPos pos, Item first, boolean toggle) {
        var editor = new Editor(test.getLevel());
        bind(test, editor, pos, first);
        if (toggle) selectToggle(test, editor, pos);
    }

    private static void selectToggle(GameTestHelper test, Editor editor, BlockPos pos) {
        var menu = editor.open(pos, pos.getCenter());
        test.assertTrue(menu.clickMenuButton(editor, 2) && !saved(test.getLevel(), pos).getBoolean("ReceiverToggle"),
                "Mode changed before Apply");
        test.assertTrue(menu.clickMenuButton(editor, 0) && saved(test.getLevel(), pos).getBoolean("ReceiverToggle"),
                "Toggle mode did not save");
    }

    private static void bind(GameTestHelper test, Editor editor, BlockPos pos, Item first) {
        var menu = editor.open(pos, pos.getCenter());
        menu.setCarried(new ItemStack(first, 8));
        menu.clicked(0, 0, ClickType.PICKUP, editor);
        test.assertTrue(menu.getCarried().getCount() == 8, "Frequency consumed an item");
        menu.setCarried(new ItemStack(Items.REDSTONE));
        menu.clicked(1, 0, ClickType.PICKUP, editor);
        editor.setPos(pos.getX() + 32, pos.getY(), pos.getZ());
        test.assertFalse(menu.clickMenuButton(editor, 0), "A player out of reach applied the frequency");
        editor.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        test.assertTrue(menu.clickMenuButton(editor, 0), "Could not apply frequency");
        menu.setCarried(ItemStack.EMPTY);
    }

    private static boolean connected(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getAnalogOutputSignal(level, pos) == 15;
    }

    static void placeTransmitter(ServerLevel level, BlockPos tx) {
        level.setBlockAndUpdate(tx, AllBlocks.REDSTONE_LINK.getDefaultState().setValue(RedstoneLinkBlock.FACING, Direction.UP));
        // Create installs its transmitter behaviour on the block entity's first NBT read.
        var data = new CompoundTag();
        data.putBoolean("Transmitter", true);
        level.getBlockEntity(tx).loadWithComponents(data, level.registryAccess());
    }

    static void tune(ServerLevel level, BlockPos pos, Item first, Item second) {
        var link = BlockEntityBehaviour.get(level, pos, LinkBehaviour.TYPE);
        if (link == null) throw new AssertionError("Missing transmitter at " + pos + " state=" + level.getBlockState(pos)
                + " support=" + level.getBlockState(pos.below()) + " entity=" + level.getBlockEntity(pos)
                + " time=" + level.getGameTime());
        link.setFrequency(true, new ItemStack(first));
        link.setFrequency(false, new ItemStack(second));
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(pos.getCenter(), Direction.UP, pos, false);
    }

    private static final class Editor extends ServerPlayer {
        Editor(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "DockReceiverTest"), ClientInformation.createDefault());
        }

        @Override public OptionalInt openMenu(MenuProvider provider) {
            containerMenu = provider.createMenu(1, getInventory(), this);
            return OptionalInt.of(1);
        }

        AbstractContainerMenu open(BlockPos pos, Vec3 world) {
            setPos(world.x, world.y - 1, world.z + 1);
            setShiftKeyDown(true);
            containerMenu = inventoryMenu;
            level().getBlockState(pos).useWithoutItem(level(), this, hit(pos));
            if (containerMenu == inventoryMenu) throw new AssertionError("Sneak-right-click did not open receiver");
            return containerMenu;
        }
    }
}
