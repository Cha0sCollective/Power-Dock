package org.cha0scollective.powerdock.mixin;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;
import org.cha0scollective.powerdock.SwivelSlipRing;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets = {
        "dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlock",
        "dev.simulated_team.simulated.content.blocks.swivel_bearing.link_block.SwivelBearingPlateBlock"
}, remap = false)
abstract class SwivelBearingHousing extends DirectionalKineticBlock implements SwivelSlipRing.Housing {
    SwivelBearingHousing(Properties properties) { super(properties); }
    @Inject(method = "<init>", at = @At("RETURN"))
    private void powerdock$originalBearing(CallbackInfo ci) {
        registerDefaultState(defaultBlockState().setValue(SwivelSlipRing.INSTALLED, false));
    }

    @Inject(method = "getShape", at = @At("RETURN"), cancellable = true)
    private void powerdock$includePosts(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx,
                                        CallbackInfoReturnable<VoxelShape> cir) {
        // Vanilla asks for the empty-context outline when deriving the housing's collision shape.
        // Only the player's outline needs the raised copper studs.
        if (ctx == CollisionContext.empty() || !state.getValue(SwivelSlipRing.INSTALLED)) return;
        boolean fixed = state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED);
        var outline = Shapes.or(cir.getReturnValue(), SwivelSlipRing.post(state, 0, fixed).getShape(),
                SwivelSlipRing.post(state, 1, fixed).getShape());
        if (SwivelSlipRing.hasParkedPlate(state))
            outline = Shapes.or(outline, SwivelSlipRing.post(state, 2, true).getShape(),
                    SwivelSlipRing.post(state, 3, true).getShape());
        cir.setReturnValue(outline);
    }
}
