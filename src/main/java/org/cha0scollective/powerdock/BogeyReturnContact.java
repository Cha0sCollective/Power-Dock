package org.cha0scollective.powerdock;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.patryk3211.powergrid.electricity.base.ElectricBlockEntity;
import org.patryk3211.powergrid.electricity.sim.SwitchedWire;

public final class BogeyReturnContact extends ElectricBlockEntity {
    private static final float WHEEL_CONTACT_RESISTANCE = .04f;
    private SwitchedWire railContact;

    public BogeyReturnContact(BlockPos pos, BlockState state) {
        super(PowerDock.BOGEY_RETURN_ENTITY.get(), pos, state);
    }
    @Override public void buildCircuit(CircuitBuilder builder) {
        builder.setTerminalCount(1);
        // PG uses a null second node for the same ground reference as its Grounding Rod.
        railContact = builder.connectSwitch(WHEEL_CONTACT_RESISTANCE, builder.terminalNode(0), null, false);
    }

    @Override public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) return;
        var bogey = worldPosition.relative(getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
        if (!getElectricBehaviour().isPaused() && Sable.HELPER.getContaining(this) instanceof ServerSubLevel body
                && !body.isRemoved()) {
            setGrounded(RailVehicles.onReturnRail(server, body, bogey));
            return;
        }
        setGrounded(false);
    }

    private void setGrounded(boolean grounded) {
        if (railContact == null || railContact.getState() == grounded) return;
        railContact.setState(grounded);
        // PG 0.6.2 skips incremental conductance updates for a wire with a null ground endpoint.
        var network = railContact.getNetwork();
        if (network != null) network.setDirty();
    }
    @Override public void onChunkUnloaded() { setGrounded(false); super.onChunkUnloaded(); }
    @Override public void remove() { setGrounded(false); super.remove(); }
}
