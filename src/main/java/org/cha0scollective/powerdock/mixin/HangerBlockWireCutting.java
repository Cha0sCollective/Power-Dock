package org.cha0scollective.powerdock.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.cha0scollective.powerdock.FeederWirePermissions;
import org.patryk3211.powergrid.electricity.wire.BlockWireEntity;
import org.patryk3211.powergrid.network.packets.BlockWireCutC2SPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = BlockWireCutC2SPacket.class, remap = false)
abstract class HangerBlockWireCutting {
    @Shadow @Final public int entityId;

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true)
    private void powerdock$checkSegmentCut(ServerPlayer player, CallbackInfo result) {
        var level = player.serverLevel();
        if (level.getEntity(entityId) instanceof BlockWireEntity wire
                && !FeederWirePermissions.mayConnect(level, player, wire.getEndpoint1(), wire.getEndpoint2())) result.cancel();
    }
}
