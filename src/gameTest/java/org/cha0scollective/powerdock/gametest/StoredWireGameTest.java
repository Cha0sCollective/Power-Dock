package org.cha0scollective.powerdock.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CarriageWires;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;

import java.util.List;
import java.util.Set;

@GameTestHolder("powerdock_train_baseline")
@PrefixGameTestTemplate(false)
public final class StoredWireGameTest {
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void storedWiresStayInsideTheirCarriage(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(1, 3, 1));
        var copy = origin.south(10);
        var device = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powergrid:creative_voltage_source")).defaultBlockState();
        for (int dx : List.of(0, 2, 4)) level.setBlockAndUpdate(origin.east(dx), device);
        var rotation = new StructurePlaceSettings().setIgnoreEntities(true).setRotation(Rotation.CLOCKWISE_90);
        level.setBlockAndUpdate(copy.south(4), device);

        test.runAtTickTime(8, () -> {
            var onboard = connect(level, origin, origin.east(2), 0);
            connect(level, origin, origin.east(4), 1);
            var template = new StructureTemplate();
            // Both wire entities have their midpoint inside. The second cable ends on the platform.
            template.fillFromWorld(level, origin, new Vec3i(4, 3, 2), true, null);
            var stored = template.save(new CompoundTag());
            test.assertTrue(stored.getList("entities", Tag.TAG_COMPOUND).size() == 2, "Fixture did not capture both PG wires");
            test.assertTrue(template.placeInWorld(level, copy, copy, rotation, level.random, 2), "Carriage blocks did not place");
            CarriageWires.place(level, stored, template.getSize(), copy, rotation);
            CarriageWires.place(level, stored, template.getSize(), copy, rotation);

            var start = new BlockWireEndpoint(copy, 0);
            var outside = new BlockWireEndpoint(copy, 1);
            var circuit = start.getElectricBehaviour(level);
            var wires = circuit.getConnections().getOrDefault(start, Set.of());
            test.assertTrue(wires.size() == 1, "Restoration must create exactly one onboard lead");
            var restored = wires.iterator().next();
            test.assertTrue(restored.isConnectedTo(copy.south(2), 0) && !onboard.getUUID().equals(restored.getUUID()),
                    "A copied cable needs rotated endpoints and its own identity");
            test.assertTrue(circuit.getConnections().getOrDefault(outside, Set.of()).isEmpty(),
                    "A trackside wire followed the carriage");
            test.succeed();
        });
    }

    private static HangingWireEntity connect(ServerLevel level, BlockPos from, BlockPos to, int pin) {
        var copper = BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire"));
        var wire = HangingWireEntity.create(level, new BlockWireEndpoint(from, pin), new BlockWireEndpoint(to, pin),
                new ItemStack(copper, 2), null);
        level.addFreshEntity(wire);
        return wire;
    }
}
