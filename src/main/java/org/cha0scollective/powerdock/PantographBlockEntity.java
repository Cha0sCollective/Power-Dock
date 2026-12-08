package org.cha0scollective.powerdock;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.electricity.base.ElectricBlockEntity;

public final class PantographBlockEntity extends ElectricBlockEntity {
    final RedstoneReceiver receiver = new RedstoneReceiver(this);

    PantographBlockEntity(BlockPos pos, BlockState state) {
        super(PowerDock.PANTOGRAPH_ENTITY.get(), pos, state);
    }

    @Override
    public void buildCircuit(CircuitBuilder builder) {
        builder.setTerminalCount(2);
    }

    public boolean connected() {
        return getBlockState().getValue(CatenaryBlock.CONNECTED);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) return;
        if (receiver.update(server)) setRaised(receiver.powered());
        if (!getBlockState().getValue(CatenaryBlock.RAISED) || getElectricBehaviour().isPaused()
                || !(Sable.HELPER.getContaining(this) instanceof ServerSubLevel body) || body.isRemoved()) {
            disconnect();
            return;
        }
        var base = body.logicalPose().transformPosition(base());
        showConnection(CatenaryLines.get(server).contact(worldPosition, base, RailVehicles.occupiedRails(body, worldPosition), trolleyPoles()));
    }

    boolean trolleyPoles() {
        return getBlockState().is(PowerDock.TROLLEY_POLES.get());
    }

    Vec3 base() {
        var center = Vec3.atLowerCornerOf(worldPosition).add(0.5, 0.3125, 0.5);
        return trolleyPoles() ? center.relative(getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING), -21 / 16.0) : center;
    }

    void toggleRaised() {
        setRaised(!getBlockState().getValue(CatenaryBlock.RAISED));
    }

    private void setRaised(boolean raised) {
        if (!(level instanceof ServerLevel server) || isRemoved() || isChunkUnloaded()
                || getBlockState().getValue(CatenaryBlock.RAISED) == raised) return;
        if (!raised) disconnect();
        server.setBlock(worldPosition, getBlockState().setValue(CatenaryBlock.RAISED, raised), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (!clientPacket) receiver.write(tag, registries);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (!clientPacket) receiver.read(tag, registries);
    }

    void disconnect() {
        if (level instanceof ServerLevel server) CatenaryLines.get(server).release(worldPosition);
        showConnection(false);
    }

    private void showConnection(boolean connected) {
        if (!(level instanceof ServerLevel) || isRemoved() || isChunkUnloaded()) return;
        var state = getBlockState();
        if (state.getBlock() instanceof CatenaryBlock<?> && state.hasProperty(CatenaryBlock.CONNECTED)
                && state.getValue(CatenaryBlock.CONNECTED) != connected) {
            level.setBlock(worldPosition, state.setValue(CatenaryBlock.CONNECTED, connected), Block.UPDATE_CLIENTS);
            level.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        disconnect();
    }

    @Override
    public void remove() {
        disconnect();
        super.remove();
    }
}
