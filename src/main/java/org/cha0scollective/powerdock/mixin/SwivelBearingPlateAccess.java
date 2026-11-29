package org.cha0scollective.powerdock.mixin;

import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Optional Simulated integration. The position is in the rotating sublevel's storage space. */
@Pseudo
@Mixin(targets = "dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity", remap = false)
public interface SwivelBearingPlateAccess {
    @Invoker("getPlatePos") BlockPos powerdock$getPlatePos();
    @Invoker("isAssembled") boolean powerdock$isAssembled();
}
