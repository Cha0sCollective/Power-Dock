package org.cha0scollective.powerdock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

final class HangerSettingsMenu extends AbstractContainerMenu {
    static final int LOWER = 0;
    static final int RAISE = 1;
    static final int NARROW = 2;
    static final int WIDEN = 3;
    static final int PREVIOUS_SPAN = 4;
    static final int NEXT_SPAN = 5;
    static final int CUT_SPAN = 6;
    static final int DEFAULT_STEEL = 15;
    static final int INVENTORY_MATERIAL = 16;
    private final DataSlot materialLow = DataSlot.standalone();
    private final DataSlot materialHigh = DataSlot.standalone();
    private final DataSlot rejected = DataSlot.standalone();
    private final DataSlot kind = DataSlot.standalone();
    private final DataSlot side = DataSlot.standalone();
    private final DataSlot leftReach = DataSlot.standalone();
    private final DataSlot rightReach = DataSlot.standalone();
    private final DataSlot feedPosts = DataSlot.standalone();

    @Nullable private final CatenaryHangerBlockEntity hanger;
    private final BlockPos rail;
    @Nullable private ServerPlayer viewer;
    private final DataSlot singleWire = DataSlot.standalone();
    private final DataSlot height = DataSlot.standalone();
    private final DataSlot width = DataSlot.standalone();
    private final DataSlot spanNumber = DataSlot.standalone();
    private final DataSlot spanCount = DataSlot.standalone();
    private final DataSlot confirmCut = DataSlot.standalone();
    @Nullable private CatenaryLines.Link shown;
    @Nullable private UUID pendingCut;

    static void open(ServerPlayer player, CatenaryHangerBlockEntity hanger, BlockPos rail) {
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> {
            var menu = new HangerSettingsMenu(id, hanger, rail);
            menu.viewer = player;
            return menu;
        },
                Component.translatable("gui.powerdock.hanger_settings")));
    }

    HangerSettingsMenu(int id, Inventory inventory) {
        this(id, null, BlockPos.ZERO);
    }

    private HangerSettingsMenu(int id, @Nullable CatenaryHangerBlockEntity hanger, BlockPos rail) {
        super(PowerDock.HANGER_SETTINGS_MENU.get(), id);
        this.hanger = hanger;
        this.rail = rail;
        addDataSlot(height);
        addDataSlot(width);
        addDataSlot(singleWire);
        addDataSlot(spanNumber);
        addDataSlot(spanCount);
        addDataSlot(confirmCut);
        for (var slot : List.of(kind, side, leftReach, rightReach, feedPosts,rejected)) addDataSlot(slot);
        addDataSlot(materialLow);
        addDataSlot(materialHigh);
        syncClearance();
    }

    FrameStyle style() { return new FrameStyle(FrameStyle.Kind.values()[kind.get()], side.get(), leftReach.get(), rightReach.get(), feedPosts.get() != 0); }

    boolean clippedFeed() { return feedPosts.get() == 2; }
    Block material() { return BuiltInRegistries.BLOCK.byId(materialHigh.get() << 16 | (materialLow.get() & 0xffff)); }
    int rejected() { return rejected.get()-1; }
    int height() { return height.get(); }
    boolean singleWire() { return singleWire.get() != 0; }
    int width() { return width.get(); }
    int spanNumber() { return spanNumber.get(); }
    int spanCount() { return spanCount.get(); }
    boolean confirmingCut() { return confirmCut.get() != 0; }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide) return true;
        return hanger != null && !hanger.isRemoved() && !hanger.isChunkUnloaded() && hanger.getLevel() == player.level()
                && !player.isSpectator() && player.canInteractWithBlock(rail, 0.75)
                && player.level().mayInteract(player, rail) && player.level().mayInteract(player, hanger.getBlockPos());
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (hanger == null || !stillValid(player)) return false;
        if (id == PREVIOUS_SPAN || id == NEXT_SPAN) return selectSpan(player, id);
        if (!(player.level() instanceof ServerLevel level)) return false;
        var edit = new HangerEditPermissions(level, player);
        if (!edit.cell(rail, Direction.UP) || !edit.endpoint(hanger.getBlockPos())) {
            pendingCut = null;
            player.displayClientMessage(Component.translatable("message.powerdock.hanger_edit_protected"), true);
            return false;
        }
        if (id == CUT_SPAN) return selectSpan(player, id);
        if (id == DEFAULT_STEEL || id >= INVENTORY_MATERIAL && id < INVENTORY_MATERIAL + Inventory.INVENTORY_SIZE) {
            Block block = Blocks.AIR;
            if (id != DEFAULT_STEEL) {
                var sample = player.getInventory().getItem(id - INVENTORY_MATERIAL);
                if (sample.isEmpty() || !(sample.getItem() instanceof BlockItem item)) return false;
                block = item.getBlock();
            }
            if (hanger.support().kind() == FrameStyle.Kind.FLOATING || block == hanger.mountMaterial()) return false;
            boolean changed = hanger.setMountMaterial(block, edit);
            if (!changed) player.displayClientMessage(Component.translatable("message.powerdock.hanger_edit_protected"), true);
            broadcastChanges();
            return changed;
        }
        if (id >= 7 && id <= 14) {
            boolean changed = hanger.setSupport(hanger.support().change(id), player);
            broadcastChanges();
            return changed;
        }
        int nextHeight = hanger.height();
        int nextWidth = hanger.width();
        switch (id) {
            case LOWER -> nextHeight = Math.max(4, nextHeight - 1);
            case RAISE -> nextHeight = Math.min(12, nextHeight + 1);
            case NARROW -> nextWidth = Math.max(3, nextWidth - 2);
            case WIDEN -> nextWidth = Math.min(13, nextWidth + 2);
            default -> { return false; }
        }
        boolean changed = hanger.setClearance(nextHeight, nextWidth, player);
        broadcastChanges();
        return changed;
    }

    private List<CatenaryLines.Link> spans() {
        if (hanger == null || !(hanger.getLevel() instanceof ServerLevel server)) return List.of();
        return List.copyOf(CatenaryLines.get(server).attached(hanger.getBlockPos()));
    }

    private boolean selectSpan(Player player, int id) {
        var links = spans();
        if (links.isEmpty()) return false;
        int index = shown == null ? -1 : links.indexOf(shown);
        if (id == CUT_SPAN) {
            if (index < 0 || !(player.level() instanceof ServerLevel level)) return false;
            var link = links.get(index);
            if (!CatenaryLines.get(level).mayEdit(level, player, List.of(link), List.of())) {
                pendingCut = null;
                player.displayClientMessage(Component.translatable("message.powerdock.catenary_protected_span"), true);
                return false;
            }
            if (link.id.equals(pendingCut)) {
                CatenaryLines.get(level).cut(link);
                pendingCut = null;
            } else {
                pendingCut = link.id;
            }
        } else {
            pendingCut = null;
            int next = index < 0 ? 0 : Math.floorMod(index + (id == NEXT_SPAN ? 1 : -1), links.size());
            show(links.get(next));
        }
        broadcastChanges();
        return true;
    }

    private void show(@Nullable CatenaryLines.Link link) {
        if (shown != link && viewer != null) CatenaryWireUse.showMenuPreview(viewer, containerId, link);
        shown = link;
    }

    @Override
    public void broadcastChanges() {
        syncClearance();
        if (viewer != null) {
            var links = spans();
            if (shown == null || !links.contains(shown)) {
                pendingCut = null;
                show(links.isEmpty() ? null : links.getFirst());
            }
            spanCount.set(links.size());
            spanNumber.set(shown == null ? 0 : links.indexOf(shown) + 1);
            confirmCut.set(pendingCut == null ? 0 : 1);
        }
        super.broadcastChanges();
    }

    private void syncClearance() {
        if (hanger != null) {
            var style = hanger.support();
            int material = BuiltInRegistries.BLOCK.getId(hanger.mountMaterial());
            materialLow.set(material & 0xffff);
            materialHigh.set(material >>> 16);
            rejected.set(hanger.wiring.rejected+1);
            kind.set(style.kind().ordinal());
            side.set(style.side());
            leftReach.set(style.leftReach());
            rightReach.set(style.rightReach());
            feedPosts.set(hanger.clipped.external ? 2 : style.terminals() ? 1 : 0);
            height.set(hanger.height());
            width.set(hanger.width());
            singleWire.set(hanger.singleWire() ? 1 : 0);
        }
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
