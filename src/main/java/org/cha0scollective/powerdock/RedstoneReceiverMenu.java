package org.cha0scollective.powerdock;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

final class RedstoneReceiverMenu extends AbstractContainerMenu {
    static final int FIRST_X = 69;
    static final int SECOND_X = 91;
    static final int FREQUENCY_Y = 43;
    static final int INVENTORY_Y = 102;
    static final int APPLY = 0;
    static final int CLEAR = 1;
    static final int CHANGE_MODE = 2;
    private static final int NO_MODE = -1, STEADY = 0, TOGGLE = 1;
    private static final int FREQUENCY_SLOTS = 2;

    @Nullable private final RedstoneReceiver receiver;
    private final DataSlot mode = DataSlot.standalone();
    private final SimpleContainer draft = new SimpleContainer(FREQUENCY_SLOTS);

    static void open(ServerPlayer player, RedstoneReceiver receiver) {
        if (player.isSpectator()) return;
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> new RedstoneReceiverMenu(id, inventory, receiver),
                Component.translatable("gui.powerdock.redstone_receiver", receiver.owner.getBlockState().getBlock().getName())));
    }

    RedstoneReceiverMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    RedstoneReceiverMenu(int id, Inventory inventory, @Nullable RedstoneReceiver receiver) {
        super(PowerDock.RECEIVER_MENU.get(), id);
        this.receiver = receiver;
        mode.set(NO_MODE);
        if (receiver != null && receiver.supportsToggle()) mode.set(receiver.toggleMode() ? TOGGLE : STEADY);
        addDataSlot(mode);
        if (receiver != null) {
            draft.setItem(0, receiver.item(true));
            draft.setItem(1, receiver.item(false));
        }
        addSlot(new FrequencySlot(0, FIRST_X));
        addSlot(new FrequencySlot(1, SECOND_X));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, INVENTORY_Y + 58));
        }
    }

    boolean hasMode() {
        return mode.get() != NO_MODE;
    }

    boolean toggleMode() {
        return mode.get() == TOGGLE;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide) return true;
        if (receiver == null || receiver.owner.isRemoved() || receiver.owner.isChunkUnloaded()
                || receiver.owner.getLevel() != player.level() || player.isSpectator()) return false;
        var pos = receiver.owner.getBlockPos();
        var level = player.level();
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) == receiver.owner
                && level.mayInteract(player, pos) && player.canInteractWithBlock(pos, 1);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < 0 || slotId >= FREQUENCY_SLOTS) {
            super.clicked(slotId, button, clickType, player);
        } else if (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE) {
            draft.setItem(slotId, clickType == ClickType.PICKUP && button == 0
                    ? getCarried().copyWithCount(1) : ItemStack.EMPTY);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotId) {
        if (slotId >= FREQUENCY_SLOTS && slotId < slots.size()) {
            var stack = getSlot(slotId).getItem();
            if (!stack.isEmpty()) {
                for (int i = 0; i < FREQUENCY_SLOTS; i++) {
                    if (!draft.getItem(i).isEmpty()) continue;
                    draft.setItem(i, stack.copyWithCount(1));
                    break;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!stillValid(player)) return false;
        if (id == CHANGE_MODE && receiver != null && receiver.supportsToggle()) {
            mode.set(toggleMode() ? STEADY : TOGGLE);
            broadcastChanges();
            return true;
        }
        if (id == CLEAR) {
            draft.clearContent();
            broadcastChanges();
            return true;
        }
        if (id == APPLY && receiver != null) {
            if (!(player instanceof ServerPlayer editor)
                    || !new HangerEditPermissions(editor.serverLevel(), editor).cell(receiver.owner.getBlockPos(), Direction.UP)) {
                player.displayClientMessage(Component.translatable("message.powerdock.receiver_edit_protected"), true);
                return false;
            }
            receiver.configure(draft.getItem(0), draft.getItem(1), toggleMode());
            return true;
        }
        return false;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return slot.container != draft;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != draft;
    }

    private final class FrequencySlot extends Slot {
        FrequencySlot(int index, int x) {
            super(draft, index, x, FREQUENCY_Y);
        }

        @Override public boolean isFake() { return true; }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return false; }
    }
}
