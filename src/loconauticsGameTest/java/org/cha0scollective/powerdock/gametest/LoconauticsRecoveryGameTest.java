package org.cha0scollective.powerdock.gametest;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.UUID;

@GameTestHolder("powerdock_loconautics_tests")
@PrefixGameTestTemplate(false)
public final class LoconauticsRecoveryGameTest {
    private static boolean failed;

    public static Object transientLookup(UUID id) {
        if (!failed) {
            failed = true;
            throw new IllegalStateException("Test carriage registry temporarily unavailable");
        }
        return null;
    }

    @GameTest(template = "empty")
    public static void carriageLookupRecoversOnNextCall(GameTestHelper test) throws ReflectiveOperationException {
        var pos = test.absolutePos(new BlockPos(2, 4, 2));
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        var body = SubLevelAssemblyHelper.assembleBlocks(level, pos, List.of(pos), new BoundingBox3i(pos, pos));
        var type = Class.forName("org.cha0scollective.powerdock.LoconauticsCompatibility");
        var identify = type.getDeclaredMethod("isRailCarriage", dev.ryanhcode.sable.sublevel.ServerSubLevel.class);
        identify.setAccessible(true);
        test.assertTrue(body != null && !(boolean) identify.invoke(null, body), "Native carriage lookup must recognize an ordinary airship");
        var otherPos = pos.east(2);
        level.setBlockAndUpdate(otherPos, Blocks.STONE.defaultBlockState());
        var otherBody = SubLevelAssemblyHelper.assembleBlocks(level, otherPos, List.of(otherPos), new BoundingBox3i(otherPos, otherPos));
        test.assertTrue(otherBody != null && otherBody != body, "Expected a second independent airship");
        var registry = Class.forName(type.getName() + "$Registry");
        var lookup = registry.getDeclaredField("lookup");
        lookup.setAccessible(true);
        var original = lookup.get(null);
        try {
            failed = false;
            lookup.set(null, LoconauticsRecoveryGameTest.class.getMethod("transientLookup", UUID.class));
            test.assertTrue((boolean) identify.invoke(null, body), "Unsafe mechanical capture during lookup failure");
            test.assertFalse((boolean) identify.invoke(null, otherBody), "Carriage lookup stayed disabled after recovery");
        } finally {
            lookup.set(null, original);
        }
        test.succeed();
    }
}
