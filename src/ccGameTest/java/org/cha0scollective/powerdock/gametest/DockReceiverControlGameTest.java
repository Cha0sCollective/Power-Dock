package org.cha0scollective.powerdock.gametest;

import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.Set;

@GameTestHolder("powerdock_cc_tests")
@PrefixGameTestTemplate(false)
public final class DockReceiverControlGameTest {
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void computerOverrideAndWirelessRedstone(GameTestHelper test) {
        computerOverride(test, false);
    }

    @GameTest(template = "empty", timeoutTicks = 500)
    public static void computerOverrideAndWirelessToggle(GameTestHelper test) {
        computerOverride(test, true);
    }

    private static void computerOverride(GameTestHelper test, boolean toggle) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var computerPos = pos.south();
        var tx = computerPos.south();
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:pin_dock")).defaultBlockState());
        level.setBlockAndUpdate(computerPos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("computercraft:computer_normal"))
                .defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        level.setBlockAndUpdate(tx.below(), Blocks.STONE.defaultBlockState());
        DockReceiverGameTest.placeTransmitter(level, tx);
        var channel = toggle ? Items.AMETHYST_SHARD : Items.DIAMOND;
        DockReceiverGameTest.bind(test, pos, channel, toggle);
        test.runAtTickTime(8, () -> {
            DockReceiverGameTest.tune(level, tx, channel, Items.REDSTONE);
            var computer = ((AbstractComputerBlockEntity)level.getBlockEntity(computerPos)).createServerComputer();
            var files = computer.createRootMount();
            try (var lua = DockReceiverControlGameTest.class.getResourceAsStream("/data/powerdock_cc_tests/programs/dock_receiver.lua");
                 var startup = Channels.newOutputStream(files.openFile("startup.lua", Set.of(
                         StandardOpenOption.WRITE, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)))) {
                startup.write(("local toggle = " + toggle + "\n").getBytes(StandardCharsets.UTF_8));
                lua.transferTo(startup);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            computer.turnOn();
            test.succeedWhen(() -> {
                try {
                    test.assertTrue(files.exists("result.txt"), "Waiting for dock receiver Lua check");
                    try (var result = Channels.newInputStream(files.openForRead("result.txt"))) {
                        var status = new String(result.readAllBytes(), StandardCharsets.UTF_8).strip();
                        test.assertTrue(status.equals("ok"), "Dock receiver Lua check: " + status);
                    }
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });
        });
    }
}
