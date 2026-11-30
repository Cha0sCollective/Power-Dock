package org.cha0scollective.powerdock.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("powerdock_single_wire")
@PrefixGameTestTemplate(false)
public final class SingleWireHandoffTest {
    @GameTest(template="empty",timeoutTicks=1200)
    public static void handoff(GameTestHelper test) {
        CatenaryPassingLoopGameTest.singleWireHandoff(test);
    }
}
