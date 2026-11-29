package org.cha0scollective.powerdock.mixin;

import net.minecraft.world.entity.player.Player;
import org.cha0scollective.powerdock.FeederWirePermissions;
import org.patryk3211.powergrid.electricity.wire.BaseWireEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BaseWireEntity.class, remap = false)
abstract class HangerWireCutting {
    @Inject(method = "cut", at = @At("HEAD"), cancellable = true)
    private void powerdock$checkCut(Player player, boolean insulated, CallbackInfo result) {
        var wire = (BaseWireEntity)(Object)this;
        if (!FeederWirePermissions.mayConnect(wire.level(), player, wire.getEndpoint1(), wire.getEndpoint2())) result.cancel();
    }
}
