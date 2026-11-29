package org.cha0scollective.powerdock;

import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.ryanhcode.sable.Sable;
import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.electricity.base.ElectricBlockEntity;

import javax.annotation.Nullable;

final class RedstoneReceiver {
    final ElectricBlockEntity owner;
    @Nullable private Couple<Frequency> receiver;
    @Nullable private Boolean lastInput;
    private boolean toggle;
    private boolean latched;
    private boolean waitingForSavedTransmitter;
    private int lastPowerVersion;
    private long nextReceiverCheck;

    RedstoneReceiver(ElectricBlockEntity owner) {
        this.owner = owner;
    }

    ItemStack item(boolean first) {
        return receiver == null ? ItemStack.EMPTY : receiver.get(first).getStack().copyWithCount(1);
    }

    boolean supportsToggle() {
        return owner instanceof PowerDockBlockEntity;
    }

    boolean toggleMode() {
        return toggle;
    }

    void configure(ItemStack first, ItemStack second, boolean useToggle) {
        useToggle = useToggle && supportsToggle();
        if (toggle == useToggle && ItemStack.isSameItemSameComponents(item(true), first)
                && ItemStack.isSameItemSameComponents(item(false), second)) return;
        readFrequency(first, second);
        toggle = useToggle;
        latched = false;
        // Establish the starting signal so applying a binding to a powered link is not a button press.
        if (supportsToggle() && owner.getLevel() instanceof ServerLevel server) update(server);
        owner.setChanged();
    }

    private void readFrequency(ItemStack first, ItemStack second) {
        receiver = first.isEmpty() && second.isEmpty() ? null
                : Couple.create(Frequency.of(first.copyWithCount(1)), Frequency.of(second.copyWithCount(1)));
        lastInput = null;
        waitingForSavedTransmitter = false;
        nextReceiverCheck = 0;
    }

    boolean powered() {
        return toggle ? latched : Boolean.TRUE.equals(lastInput);
    }

    boolean update(ServerLevel server) {
        if (receiver == null) return false;
        // Check short pulses when Create updates its link network. Still check range as a craft moves.
        var network = Create.REDSTONE_LINK_NETWORK_HANDLER;
        if (server.getGameTime() < nextReceiverCheck && (!toggle || lastPowerVersion == network.globalPowerVersion.get())) return false;
        if (toggle) lastPowerVersion = network.globalPowerVersion.get();
        nextReceiverCheck = server.getGameTime() + 4;
        var links = network.networksIn(server).get(receiver);
        boolean powered = false;
        if (links != null) {
            var position = worldCenter(server, owner.getBlockPos());
            double range = AllConfigs.server().logistics.linkRange.get();
            // A moving receiver can enter or leave range without the transmitter changing power.
            for (var link : links) {
                if (!link.isAlive()) continue;
                boolean transmitting = link.getTransmittedStrength() > 0;
                if (!transmitting && (!waitingForSavedTransmitter || link.isListening())) continue;
                if (position.distanceToSqr(worldCenter(server, link.getLocation())) < range * range) {
                    waitingForSavedTransmitter = false;
                    if (transmitting) {
                        powered = true;
                        break;
                    }
                }
            }
        }
        // An unloaded transmitter is not evidence that a held button was released during a restart.
        if (waitingForSavedTransmitter || lastInput != null && lastInput == powered) return false;
        boolean rising = Boolean.FALSE.equals(lastInput) && powered;
        lastInput = powered;
        if (!toggle) return true;
        if (rising) latched = !latched;
        owner.setChanged(); // Persist both the latch and the last sampled input.
        return rising;
    }

    private static Vec3 worldCenter(ServerLevel level, BlockPos pos) {
        var center = Vec3.atCenterOf(pos);
        var body = Sable.HELPER.getContaining(level, pos);
        return body == null ? center : body.logicalPose().transformPosition(center);
    }

    void write(CompoundTag tag, HolderLookup.Provider registries) {
        if (toggle) {
            tag.putBoolean("ReceiverToggle", true);
            if (latched) tag.putBoolean("ReceiverLatched", true);
            if (Boolean.TRUE.equals(lastInput)) tag.putBoolean("ReceiverInputHigh", true);
        }
        if (receiver != null) {
            tag.put("ReceiverFirst", item(true).saveOptional(registries));
            tag.put("ReceiverSecond", item(false).saveOptional(registries));
        }
    }

    void read(CompoundTag tag, HolderLookup.Provider registries) {
        readFrequency(ItemStack.parseOptional(registries, tag.getCompound("ReceiverFirst")),
                ItemStack.parseOptional(registries, tag.getCompound("ReceiverSecond")));
        toggle = supportsToggle() && tag.getBoolean("ReceiverToggle");
        latched = toggle && receiver != null && tag.getBoolean("ReceiverLatched");
        waitingForSavedTransmitter = toggle && receiver != null && tag.getBoolean("ReceiverInputHigh");
        if (waitingForSavedTransmitter) lastInput = true;
    }
}
