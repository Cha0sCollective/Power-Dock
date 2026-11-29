package org.cha0scollective.powerdock.mixin;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.cha0scollective.powerdock.SwivelSlipRing;
import org.patryk3211.powergrid.electricity.base.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;

@Pseudo
@Mixin(targets = {
        "dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity",
        "dev.simulated_team.simulated.content.blocks.swivel_bearing.link_block.SwivelBearingPlateBlockEntity"
}, remap = false)
abstract class SwivelBearingElectrical extends KineticBlockEntity implements SwivelSlipRing.Socket {
    @Unique private SwivelSlipRing.Bridge powerdock$bridge;

    SwivelBearingElectrical(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public int terminalCount() {
        var state = getBlockState();
        if (!state.getValue(SwivelSlipRing.INSTALLED)) return 0;
        return SwivelSlipRing.hasParkedPlate(state) ? 4 : 2;
    }
    @Override public ITerminalPlacement terminal(BlockState state, int index) {
        return SwivelSlipRing.post(state, index, (Object)this instanceof SwivelBearingPlateAccess);
    }
    @Override public void buildCircuit(CircuitBuilder builder) {
        boolean housing = (Object)this instanceof SwivelBearingPlateAccess;
        builder.setTerminalCount(housing ? 4 : 2);
        if (housing) {
            builder.connect(SwivelSlipRing.CONTACT_RESISTANCE, builder.terminalNode(0), builder.terminalNode(2));
            builder.connect(SwivelSlipRing.CONTACT_RESISTANCE, builder.terminalNode(1), builder.terminalNode(3));
        }
    }

    @Override public void addBehavioursDeferred(List<BlockEntityBehaviour> behaviours) {
        super.addBehavioursDeferred(behaviours);
        if (getBlockState().getValue(SwivelSlipRing.INSTALLED) && getBehaviour(ElectricBehaviour.TYPE) == null)
            behaviours.add(new ElectricBehaviour(this));
    }
    @Override public void powerdock$ensureCircuit() {
        if (getBlockState().getValue(SwivelSlipRing.INSTALLED) && getBehaviour(ElectricBehaviour.TYPE) == null)
            attachBehaviourLate(new ElectricBehaviour(this));
    }
    @Inject(method = "tick", at = @At("TAIL"))
    private void powerdock$conduct(CallbackInfo ci) {
        powerdock$syncPlate();
    }
    @Override public void powerdock$syncPlate() {
        if (!getBlockState().getValue(SwivelSlipRing.INSTALLED)) return;
        powerdock$ensureCircuit();
        if (level instanceof ServerLevel server && (Object)this instanceof SwivelBearingPlateAccess bearing) {
            if (powerdock$bridge == null) powerdock$bridge = new SwivelSlipRing.Bridge();
            powerdock$bridge.tick(server, this, bearing);
        }
    }
    @Inject(method = "remove", at = @At("HEAD"))
    private void powerdock$disconnect(CallbackInfo ci) {
        if (powerdock$bridge != null) powerdock$bridge.open();
        var circuit = getBehaviour(ElectricBehaviour.TYPE);
        if (circuit != null) circuit.remove();
    }
    @Override public void onChunkUnloaded() {
        if (powerdock$bridge != null) powerdock$bridge.open();
        super.onChunkUnloaded();
    }
}
