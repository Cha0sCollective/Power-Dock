package org.cha0scollective.powerdock.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.cha0scollective.powerdock.FeederWirePermissions;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = IElectric.class, remap = false)
interface HangerWireConnections {
    @Inject(method = "makeHangingWireConnection", at = @At("HEAD"), cancellable = true)
    private static void powerdock$checkHangingWire(Level level, BlockWireEndpoint from, BlockWireEndpoint to,
            UseOnContext context, CallbackInfoReturnable<InteractionResult> result) {
        if (!FeederWirePermissions.mayConnect(level, context.getPlayer(), from, to)) result.setReturnValue(InteractionResult.FAIL);
    }
}
