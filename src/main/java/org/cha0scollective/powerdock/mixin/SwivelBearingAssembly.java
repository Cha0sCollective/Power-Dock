package org.cha0scollective.powerdock.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.cha0scollective.powerdock.SwivelSlipRing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity", remap = false)
abstract class SwivelBearingAssembly {
    @Inject(method = "assemble", at = @At("RETURN"))
    private void powerdock$wireAssembledPlate(CallbackInfo ci) {
        ((SwivelSlipRing.Socket)(Object)this).powerdock$syncPlate();
    }

    @Inject(method = "disassemble", at = @At(value = "INVOKE",
            target = "Ldev/simulated_team/simulated/content/blocks/swivel_bearing/SwivelBearingBlockEntity;destroyPlate()V"))
    private void powerdock$parkMovingWires(CallbackInfo ci) {
        var body = (BlockEntity)(Object)this;
        if (body.getLevel() instanceof ServerLevel level && body.getBlockState().getValue(SwivelSlipRing.INSTALLED))
            SwivelSlipRing.parkLeads(level, body, ((SwivelBearingPlateAccess)(Object)this).powerdock$getPlatePos());
    }
}
