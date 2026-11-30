package org.cha0scollective.powerdock.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("powerdock_train_baseline")
@PrefixGameTestTemplate(false)
public final class TrainOptionalGameTest {
    @GameTest(template = "empty", timeoutTicks = 180)
    public static void shipDocksWithoutTrainMods(GameTestHelper test) {
        test.assertTrue(!ModList.get().isLoaded("simurail") && !ModList.get().isLoaded("loconautics"),
                "The no-train baseline loaded a train mod");
        DockingGameTest.alignsConductsAndReleases(test);
    }
}
