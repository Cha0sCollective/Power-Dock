package org.cha0scollective.powerdock.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.patryk3211.powergrid.collections.ModdedDataComponents;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.wire.BaseWireEntity;
import org.patryk3211.powergrid.electricity.wire.WireItem;

import net.neoforged.neoforge.event.level.ChunkEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.UUID;

@EventBusSubscriber(modid = "powerdock_tests")
public final class OrdinaryWireCheck {
    private static final BlockPos NEAR = new BlockPos(1608, 150, 1608);
    private static final BlockPos FAR = NEAR.east(9);
    private static final int SPACING = 192;
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static Editor editor;
    private static UUID original;
    private static UUID feederWire;
    private static final Set<ChunkPos> evicted = new HashSet<>();
    private static int rows;

    @SubscribeEvent
    public static void unloaded(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        for (int i = 0; i < rows; i++) {
            if (event.getChunk().getPos().equals(new ChunkPos(FAR.south(i * SPACING)))) evicted.add(event.getChunk().getPos());
        }
    }
    private static ItemStack pending;
    private static int ticks;
    private static int stage;
    private static int reloadTick;
    private static final OrdinaryWireCircuit circuit = new OrdinaryWireCircuit();

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        var level = server.overworld();
        if (stage == 6) return;
        try {
            ++ticks;
            require(ticks < 1400, "Timed out in stage " + stage + ", evicted " + evicted.size());
            if (stage == 0) {
                boolean dock = ModList.get().isLoaded("powerdock");
                require(dock == "dock".equals(System.getProperty("powerdock.test.wireCase")), "Wrong mod set");
                LogUtils.getLogger().info("WIRE_ENV powerdock={} powergrid={}", dock,
                        ModList.get().getModContainerById("powergrid").orElseThrow().getModInfo().getVersion());
                rows = dock ? 3 : 2;
                editor = new Editor(level);
                for (int row = 0; row < rows; row++) {
                    var near = NEAR.south(row * SPACING);
                    force(level, near.west(32), true);
                    force(level, near, true);
                    force(level, near.east(9), true);
                    connector(level, near);
                    if (row == 2) {
                        level.setBlockAndUpdate(near.east(9), BuiltInRegistries.BLOCK.get(
                                ResourceLocation.parse("powerdock:catenary_hanger")).defaultBlockState());
                    } else connector(level, near.east(9));
                    if (dock && row == 1) {
                        // An unrelated feeder in the ordinary wire's remote chunk must not protect that wire.
                        level.setBlockAndUpdate(near.east(9).above(10), BuiltInRegistries.BLOCK.get(
                                ResourceLocation.parse("powerdock:catenary_hanger")).defaultBlockState());
                    }
                    for (var cell : BlockPos.betweenClosed(near.offset(-2, -2, -2), near.offset(11, -2, 2))) {
                        level.setBlockAndUpdate(cell, Blocks.STONE.defaultBlockState());
                    }
                }
                stage++;
            } else if (stage == 1 && ticks >= 20) {
                editor.hold("insulated_copper_wire", 64);
                editor.click(FAR);
                require(editor.pending(), "First click did not select the far connector");
                pending = editor.getMainHandItem();
                var near = NEAR.south(SPACING);
                editor.hold("insulated_copper_wire", 64);
                editor.click(near.east(9));
                String result = editor.click(near);
                var wires = wires(level, near);
                require(wires.size() == 1 && !editor.pending(), "Loaded control failed to place one wire");
                original = wires.getFirst().getUUID();
                log("loaded", result, level, near);
                if (rows == 3) {
                    var end = NEAR.south(2 * SPACING);
                    editor.hold("insulated_copper_wire", 64);
                    editor.click(end.east(9));
                    editor.click(end);
                    require(wires(level, end).size() == 1, "Loaded control did not connect the feeder");
                    feederWire = wires(level, end).getFirst().getUUID();
                }
                for (int row = 0; row < rows; row++) {
                    force(level, NEAR.south(row * SPACING).west(32), false);
                    force(level, NEAR.south(row * SPACING), false);
                    force(level, FAR.south(row * SPACING), false);
                }
                stage++;
            } else if (stage == 2) {
                if (evicted.size() != rows) return;
                for (int row = 0; row < rows; row++) force(level, NEAR.south(row * SPACING).west(32), true);
                stage++;
            } else if (stage == 3) {
                for (int row = 0; row < rows; row++) {
                    var near = NEAR.south(row * SPACING);
                    if (!level.hasChunkAt(near) || !absent(level, near.east(9))) return;
                }
                if (!(level.getEntity(original) instanceof BaseWireEntity wire)) return;
                if (feederWire != null && !(level.getEntity(feederWire) instanceof BaseWireEntity)) return;
                editor.setItemInHand(HAND, pending);
                require(editor.pending(), "Selection lost before finishing");
                String result = editor.click(NEAR);
                log("finish", result, level, NEAR);
                require(absent(level, FAR.south(SPACING)), "Cut district loaded before cut");
                editor.hold("wire_cutter", 1);
                editor.setPos(wire.getX(), wire.getY(), wire.getZ() + 1);
                editor.feedback = "";
                var cut = editor.interactOn(wire, HAND);
                log("cut", cut.name() + "/removed=" + wire.isRemoved(), level, NEAR.south(SPACING));
                if (feederWire != null) {
                    var guarded = (BaseWireEntity)level.getEntity(feederWire);
                    var end = NEAR.south(2 * SPACING);
                    editor.feedback = "";
                    editor.setPos(guarded.getX(), guarded.getY(), guarded.getZ() + 1);
                    int before = wireItems(level, end);
                    editor.interactOn(guarded, HAND);
                    require(!guarded.isRemoved() && wireItems(level, end) == before && absent(level, end.east(9))
                            && editor.feedback.contains("Load both ends"), "Lost unloaded feeder protection");
                    LogUtils.getLogger().info("UNLOADED_FEEDER_CUT_BLOCKED");
                }
                for (int row = 0; row < rows; row++) {
                    force(level, NEAR.south(row * SPACING), true);
                    force(level, FAR.south(row * SPACING), true);
                }
                reloadTick = ticks + 30;
                stage++;
            } else if (stage == 4 && ticks >= reloadTick) {
                require(level.hasChunkAt(FAR) && level.hasChunkAt(FAR.south(SPACING)), "Reload failed");
                LogUtils.getLogger().info("WIRE_OBS reload finishedWires={} cutWires={} selected={} wireItems={}",
                        wires(level, NEAR).size(), wires(level, NEAR.south(SPACING)).size(),
                        pending.has(ModdedDataComponents.CONNECTION_DATA.get()), wireItems(level, NEAR.south(SPACING)));
                require(wires(level, NEAR).isEmpty() && pending.has(ModdedDataComponents.CONNECTION_DATA.get()),
                        "Failed connection did not retain selection");
                editor.setItemInHand(HAND, pending);
                editor.click(NEAR);
                require(!editor.pending() && wires(level, NEAR).size() == 1, "Could not retry retained selection after reload");
                if (feederWire != null) {
                    var restored = (BaseWireEntity)level.getEntity(feederWire);
                    require(restored != null, "Protected wire vanished on reload");
                    editor.hold("wire_cutter", 1);
                    editor.setPos(restored.getX(), restored.getY(), restored.getZ() + 1);
                    editor.interactOn(restored, HAND);
                    require(restored.isRemoved(), "Public feeder stayed locked after reload");
                }
                stage++;
            } else if (stage == 5 && circuit.tick(level, editor)) {
                LogUtils.getLogger().info("ORDINARY_WIRE_PASS");
                stop(level);
            }
        } catch (Throwable e) {
            LogUtils.getLogger().error("ORDINARY_WIRE_FAILURE at tick " + ticks, e);
            stop(level);
        }
    }

    private static void stop(ServerLevel level) {
        stage = 6;
        if (editor != null) editor.channel.finishAndReleaseAll();
        level.getServer().halt(false);
    }

    static void require(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:" + name));
    }

    private static void log(String step, String result, ServerLevel level, BlockPos near) {
        LogUtils.getLogger().info("WIRE_OBS {} result={} count={} selected={} damage={} wires={} wireItems={} farLoaded={} feedback=[{}]",
                step, result, editor.getMainHandItem().getCount(), editor.pending(), editor.getMainHandItem().getDamageValue(),
                wires(level, near).size(), wireItems(level, near), level.hasChunkAt(near.east(9)), editor.feedback);
    }

    private static AABB area(BlockPos near) {
        return new AABB(near).expandTowards(10, 0, 0).inflate(4);
    }

    private static List<BaseWireEntity> wires(ServerLevel level, BlockPos near) {
        return level.getEntitiesOfClass(BaseWireEntity.class, area(near));
    }

    private static int wireItems(ServerLevel level, BlockPos near) {
        var wire = item("insulated_copper_wire");
        return editor.getInventory().countItem(wire) + level.getEntitiesOfClass(ItemEntity.class, area(near)).stream()
                .map(ItemEntity::getItem).filter(stack -> stack.is(wire)).mapToInt(ItemStack::getCount).sum();
    }

    static void force(ServerLevel level, BlockPos pos, boolean force) {
        var chunk = new ChunkPos(pos);
        level.setChunkForced(chunk.x, chunk.z, force);
    }

    static boolean absent(ServerLevel level, BlockPos pos) {
        var chunk = new ChunkPos(pos);
        return !level.getForcedChunks().contains(chunk.toLong()) && !level.hasChunkAt(pos)
                && level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null;
    }

    private static void connector(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powergrid:wire_connector"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private static final class Editor extends ServerPlayer {
        final EmbeddedChannel channel;
        BlockHitResult hit;
        String feedback = "";

        Editor(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "WireTester"), ClientInformation.createDefault());
            var conn = new Connection(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(conn);
            connection = new ServerGamePacketListenerImpl(level.getServer(), conn, this,
                    CommonListenerCookie.createInitial(getGameProfile(), false));
            NetworkRegistry.configureMockConnection(conn);
        }

        @Override public HitResult pick(double range, float partial, boolean fluids) { return hit; }
        @Override public void displayClientMessage(Component message, boolean overlay) { feedback += message.getString(); }
        void hold(String name, int count) { setItemInHand(HAND, new ItemStack(item(name), count)); }
        boolean pending() { return getMainHandItem().has(ModdedDataComponents.CONNECTION_DATA.get()); }

        String click(BlockPos pos) {
            var point = Vec3.atLowerCornerOf(pos).add(IElectric.getAt(level(), pos).terminal(level().getBlockState(pos), 0).getOrigin());
            setPos(point.x, point.y, point.z + 1);
            hit = new BlockHitResult(point, Direction.UP, pos, false);
            feedback = "";
            var result = WireItem.useOn(this, HAND, pos, Direction.UP);
            return String.valueOf(result.value()) + "/" + result.interruptsFurtherEvaluation();
        }
    }
}
