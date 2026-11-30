package org.cha0scollective.powerdock.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;

import java.util.OptionalInt;
import java.util.UUID;

@GameTestHolder("powerdock_tests")
@PrefixGameTestTemplate(false)
public final class HangerMaterialGameTest {
    @GameTest(template = "empty")
    public static void dualWireMountFinishes(GameTestHelper test) throws ReflectiveOperationException {
        check(test, "catenary_hanger", 912);
    }

    @GameTest(template = "empty")
    public static void singleWireMountFinishes(GameTestHelper test) throws ReflectiveOperationException {
        check(test, "single_wire_hanger", 944);
    }

    private static void check(GameTestHelper test, String id, int z) throws ReflectiveOperationException {
        var level = test.getLevel();
        var registry = level.registryAccess();
        var rail = new BlockPos(904, 90, z);
        var chunk = new ChunkPos(rail);
        level.setChunkForced(chunk.x, chunk.z, true);
        var anchor = rail.above(4);
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:" + id)).defaultBlockState();
        level.setBlockAndUpdate(anchor, state);
        var hanger = (CatenaryHangerBlockEntity)level.getBlockEntity(anchor);
        var data = hanger.saveWithoutMetadata(registry);
        var mount = new CompoundTag();
        mount.putDouble("X", .5);
        mount.putDouble("Y", -3.5);
        mount.putDouble("Z", .5);
        data.put("Mount", mount);
        data.putInt("Height", 4);
        hanger.loadWithComponents(data, registry);
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Materials"),
                ClientInformation.createDefault()) {
            @Override public void displayClientMessage(net.minecraft.network.chat.Component text, boolean overlay) {}
            @Override public OptionalInt openMenu(MenuProvider provider) {
                containerMenu = provider.createMenu(1, getInventory(), this);
                return OptionalInt.of(1);
            }
        };
        player.setPos(rail.getCenter());
        var open = Class.forName("org.cha0scollective.powerdock.HangerSettingsMenu")
                .getDeclaredMethod("open", ServerPlayer.class, CatenaryHangerBlockEntity.class, BlockPos.class);
        open.setAccessible(true);
        open.invoke(null, player, hanger, rail);
        var menu = player.containerMenu;
        var brick = new ItemStack(Blocks.BRICKS, 3);
        player.getInventory().setItem(0, brick);
        player.getInventory().setItem(1, new ItemStack(Items.STICK));
        player.getInventory().setItem(35, new ItemStack(Blocks.GLASS));
        test.assertTrue(!menu.clickMenuButton(player, 16), "Floating hanger accepted a finish");
        for (String preset : new String[]{"CANTILEVER", "PORTAL", "WALL", "CEILING"}) {
            test.assertTrue(menu.clickMenuButton(player, 8), "Could not select " + preset);
            var original = hanger.getUpdateTag(registry);
            test.assertTrue(original.getString("Support").equals(preset), "Wrong mount");
            test.assertTrue(!menu.clickMenuButton(player, 17) && !menu.clickMenuButton(player, 52),
                    "Accepted a non-block item or invalid slot");
            test.assertTrue(menu.clickMenuButton(player, 16) && brick.getCount() == 3, "Could not sample brick");
            var update = hanger.getUpdateTag(registry);
            test.assertTrue(update.getString("MountMaterial").equals("minecraft:bricks"), "Missing client update");
            update.remove("MountMaterial");
            test.assertTrue(update.equals(original), "Material changed hanger settings or wiring");
            test.assertTrue(menu.clickMenuButton(player, 51), "Could not replace brick with glass");
            var restored = BlockEntity.loadStatic(anchor, state, hanger.saveWithFullMetadata(registry), registry);
            test.assertTrue(restored != null && restored.saveWithoutMetadata(registry).getString("MountMaterial").equals("minecraft:glass"),
                    "Saved finish did not round-trip");
            player.getAbilities().mayBuild = false;
            test.assertTrue(!menu.clickMenuButton(player, 15), "A visitor without build permission could reset the finish");
            player.getAbilities().mayBuild = true;
            test.assertTrue(menu.clickMenuButton(player, 15) && !hanger.getUpdateTag(registry).contains("MountMaterial"),
                    "Could not restore original steel");
        }
        var invalid = hanger.saveWithoutMetadata(registry);
        invalid.putString("MountMaterial", "missingmod:retired_block");
        hanger.loadWithComponents(invalid, registry);
        test.assertTrue(!hanger.getUpdateTag(registry).contains("MountMaterial"), "Missing material did not fall back to steel");
        level.setChunkForced(chunk.x, chunk.z, false);
        test.succeed();
    }
}
