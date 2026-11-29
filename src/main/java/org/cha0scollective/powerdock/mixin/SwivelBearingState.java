package org.cha0scollective.powerdock.mixin;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import org.cha0scollective.powerdock.SwivelSlipRing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DirectionalKineticBlock.class, remap = false)
abstract class SwivelBearingState {
    @Inject(method = "createBlockStateDefinition", at = @At("RETURN"))
    private void powerdock$kitProperty(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        if ((Object)this instanceof SwivelSlipRing.Housing) builder.add(SwivelSlipRing.INSTALLED);
    }
}
