package org.cha0scollective.powerdock.mixin;

import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.cha0scollective.powerdock.FeederWirePermissions;
import org.cha0scollective.powerdock.HangerHeadBlockEntity;
import org.patryk3211.powergrid.electricity.wire.powercord.ICordEndpoint;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.powercord.CordItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CordItem.class, remap = false)
abstract class HangerCordEndpoints {
    @Inject(method = "useOn(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Ldev/architectury/event/EventResult;",
            at = @At("HEAD"), cancellable = true)
    private static void powerdock$checkCordTerminal(Player player, InteractionHand hand, BlockPos pos, Direction side,
            CallbackInfoReturnable<EventResult> result) {
        if (!FeederWirePermissions.maySelect(player.level(), player, player.getItemInHand(hand), pos))
            result.setReturnValue(EventResult.interruptFalse());
    }

    @Inject(method = "connect", at = @At("HEAD"), cancellable = true)
    private static void powerdock$checkCord(ICordEndpoint from, ICordEndpoint to, UseOnContext context,
            CallbackInfoReturnable<InteractionResult> result) {
        if (!FeederWirePermissions.mayConnect(context.getLevel(), context.getPlayer(), from, to))
            result.setReturnValue(InteractionResult.FAIL);
    }

    @Redirect(method = "useOn(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Ldev/architectury/event/EventResult;",
            at = @At(value = "NEW", target = "(Lnet/minecraft/core/BlockPos;I)Lorg/patryk3211/powergrid/electricity/wire/BlockWireEndpoint;"))
    private static BlockWireEndpoint powerdock$anchorHangerCord(BlockPos pos, int terminal, Player player,
                                                              InteractionHand hand, BlockPos clicked, Direction face) {
        var entity = player.level().getBlockEntity(pos);
        return new BlockWireEndpoint(entity instanceof HangerHeadBlockEntity head ? head.anchorPosition() : pos, terminal);
    }
}
