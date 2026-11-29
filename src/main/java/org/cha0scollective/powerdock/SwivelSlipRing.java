package org.cha0scollective.powerdock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.cha0scollective.powerdock.mixin.SwivelBearingPlateAccess;
import org.patryk3211.powergrid.electricity.base.*;
import org.patryk3211.powergrid.electricity.base.terminals.RotatedTerminalCollection;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import java.util.List;
import java.util.Set;

public final class SwivelSlipRing {
    public static final BooleanProperty INSTALLED = BooleanProperty.create("powerdock_slip_ring");
    public interface Housing {}

    public interface Socket extends IElectric, IElectricEntity {
        void powerdock$ensureCircuit();
        void powerdock$syncPlate();
    }

    // Models face north. Both banks sit on the radial rim, clear of either axial face.
    private static RotatedTerminalCollection bank(double near, double far) {
        return RotatedTerminalCollection.builder(RotatedTerminalCollection::rotateNorthToFacing)
                .with(Direction.values()).add(
                        new TerminalBoundingBox(IDecoratedTerminal.POSITIVE, 2, 15.5, near, 5, 17.5, far)
                                .withColor(IDecoratedTerminal.RED),
                        new TerminalBoundingBox(IDecoratedTerminal.NEGATIVE, 11, 15.5, near, 14, 17.5, far)
                                .withColor(IDecoratedTerminal.BLUE)).build();
    }
    private static final RotatedTerminalCollection FIXED = bank(12, 15), ROTATING = bank(.5, 3.5);
    public static final float CONTACT_RESISTANCE = .025f;

    /** Simulated shares one block between the two rims until it creates a plate on the sublevel. */
    public static boolean hasParkedPlate(BlockState state) {
        return state.getBlock().getStateDefinition().getProperty("assembled") instanceof BooleanProperty assembled
                && !state.getValue(assembled);
    }

    public static TerminalBoundingBox post(BlockState state, int pin, boolean fixed) {
        if (!state.getValue(INSTALLED) || pin < 0 || pin >= (fixed ? 4 : 2)) return null;
        return (fixed && pin < 2 ? FIXED : ROTATING).get(state.getValue(BlockStateProperties.FACING), pin % 2);
    }

    public static final class Kit extends Item {
        Kit(Properties properties) { super(properties); }
        @Override public InteractionResult onItemUseFirst(net.minecraft.world.item.ItemStack stack, UseOnContext ctx) {
            var level = ctx.getLevel();
            var pos = ctx.getClickedPos();
            var player = ctx.getPlayer();
            var state = level.getBlockState(pos);
            if (!(level.getBlockEntity(pos) instanceof SwivelBearingPlateAccess)) return InteractionResult.PASS;
            if (state.getValue(INSTALLED)) return InteractionResult.FAIL;
            if (player == null || !player.mayBuild() || !level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, ctx.getClickedFace(), stack)) return InteractionResult.FAIL;
            if (!level.isClientSide && level.setBlock(pos, state.setValue(INSTALLED, true), Block.UPDATE_ALL)) {
                stack.consume(1, player);
                ((Socket)level.getBlockEntity(pos)).powerdock$ensureCircuit();
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    /** The native bearing owns the only joint. Its exact plate owns the moving terminal identities. */
    public static final class Bridge {
        private CatenaryContacts contacts;
        private BlockEntity peer;
        public void open() {
            if (contacts != null) contacts.open();
            contacts = null;
            peer = null;
        }
        public void tick(ServerLevel level, BlockEntity body, SwivelBearingPlateAccess bearing) {
            BlockPos pos = bearing.powerdock$isAssembled() ? bearing.powerdock$getPlatePos() : null;
            var plate = pos != null && level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
            if (plate != peer || contacts != null && !contacts.live()) open();
            if (!(plate instanceof Socket socket) || plate == body || plate instanceof SwivelBearingPlateAccess) return;
            var state = plate.getBlockState();
            if (!state.getValue(INSTALLED)) {
                level.setBlock(pos, state.setValue(INSTALLED, true), Block.UPDATE_CLIENTS);
                socket.powerdock$ensureCircuit();
            }
            var local = ((Socket)body).getBehaviour(level, body.getBlockPos(), body.getBlockState());
            var remote = socket.getBehaviour(level, pos, plate.getBlockState());
            if (local == null || remote == null || local.isPaused() || remote.isPaused()) return;
            // A lead can register late when its chunk reloads. Retry using only this bearing's two pins.
            if (contacts == null || (level.getGameTime() & 15) == 0)
                moveLeads(body, local, 2, plate, 0);
            if (contacts != null) return;
            contacts = CatenaryContacts.close(level, CatenaryContacts.Terminals.block(body.getBlockPos()),
                    CatenaryContacts.Terminals.block(pos), CONTACT_RESISTANCE, CONTACT_RESISTANCE);
            if (contacts != null) peer = plate;
        }
    }

    public static void parkLeads(ServerLevel level, BlockEntity body, BlockPos platePos) {
        if (platePos == null || !level.isLoaded(platePos)) return;
        var plate = level.getBlockEntity(platePos);
        if (!(plate instanceof Socket socket) || plate instanceof SwivelBearingPlateAccess) return;
        var circuit = socket.getBehaviour(level, platePos, plate.getBlockState());
        if (circuit != null) moveLeads(plate, circuit, 0, body, 2);
    }

    private static void moveLeads(BlockEntity from, ElectricBehaviour circuit, int oldPin,
                                  BlockEntity to, int newPin) {
        var connections = circuit.getConnections();
        if (connections.isEmpty()) return;
        for (int pin = 0; pin < 2; pin++) {
            var old = new BlockWireEndpoint(from.getBlockPos(), oldPin + pin);
            var wires = connections.getOrDefault(old, Set.of());
            if (wires.isEmpty()) continue;
            var replacement = new BlockWireEndpoint(to.getBlockPos(), newPin + pin);
            // sublevelMove unregisters the old endpoint. PG moves the opposite endpoint with its own block.
            for (var wire : List.copyOf(wires)) {
                var a = wire.getEndpoint1();
                var b = wire.getEndpoint2();
                if (wire.isRemoved() || (!old.equals(a) && !old.equals(b))) continue;
                wire.sublevelMove(old.equals(a) ? replacement : a, old.equals(b) ? replacement : b);
                replacement.assignWireEntity(wire);
                wire.makeWire();
            }
        }
    }
}
