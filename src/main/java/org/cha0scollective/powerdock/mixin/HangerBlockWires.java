package org.cha0scollective.powerdock.mixin;

import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.cha0scollective.powerdock.FeederWirePermissions;
import org.patryk3211.powergrid.electricity.wire.BlockWireEntity;
import org.patryk3211.powergrid.electricity.wire.IWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.WireItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = WireItem.class, remap = false)
abstract class HangerBlockWires {
    @Inject(method = "connect", at = @At("HEAD"), cancellable = true)
    private static void powerdock$checkBlockWire(Level level, ItemStack stack, Player player,
            IWireEndpoint from, IWireEndpoint to, CallbackInfoReturnable<InteractionResultHolder<BlockWireEntity>> result) {
        if (!FeederWirePermissions.mayConnect(level, player, from, to)) result.setReturnValue(InteractionResultHolder.fail(null));
    }
}
