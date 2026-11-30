package org.cha0scollective.powerdock;

import com.simibubi.create.content.trains.bogey.AbstractBogeyBlock;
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
                && !body.isRemoved() && server.getBlockState(bogey).getBlock() instanceof AbstractBogeyBlock) {
            var wheel = LoconauticsCompatibility.wheel(body, bogey);
            if (wheel != null && CatenaryLines.get(server).onSingleWireRail(wheel)) {
                setGrounded(true);
                return;
            }
        }
        setGrounded(false);
    }

    private void setGrounded(boolean grounded) {
        if (railContact != null && railContact.getState() != grounded) railContact.setState(grounded);
    }
    @Override public void onChunkUnloaded() { setGrounded(false); super.onChunkUnloaded(); }
    @Override public void remove() { setGrounded(false); super.remove(); }
}
