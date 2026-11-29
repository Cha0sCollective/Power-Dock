package org.cha0scollective.powerdock.gametest;

import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;
import org.cha0scollective.powerdock.HangerHeadBlockEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.commands.arguments.EntityAnchorArgument;

import com.mapter.aeroclaims.claim.Claim;
import com.mapter.aeroclaims.claim.ClaimManager;
import com.mapter.aeroclaims.claim.ClaimSavedData;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackPropagator;
import com.simibubi.create.content.trains.track.TrackShape;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.patryk3211.powergrid.collections.ModdedDataComponents;
import org.patryk3211.powergrid.electricity.wire.BaseWireEntity;
import org.patryk3211.powergrid.electricity.wire.WireItem;
import org.patryk3211.powergrid.electricity.wire.powercord.CordEntity;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.server.api.OpenPACServerAPI;

import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = "powerdock_tests")
@GameTestHolder("powerdock_tests")
@PrefixGameTestTemplate(false)
public final class FeederSpanClaimGameTest {
    private static final String PROVIDER = System.getProperty("powerdock.test.feederSpanClaim");
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final BlockPos RAIL = new BlockPos(512, 94, 519);
    private static final int LENGTH = 57;
    private static int ticks;
    private static boolean finished;

    private static int placementEvents;

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Editor) placementEvents++;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (PROVIDER == null) return;
        var server = event.getServer();
        if (++ticks == 20) server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPosition(new Vec3(160, 80, 160)), "test runall");
        if (finished || ticks > 400) server.halt(false);
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void feederAndSpanPermissions(GameTestHelper test) {
        var level = test.getLevel();
        Set<ChunkPos> chunks = new HashSet<>();
        for (int x = 0; x < LENGTH; x++) chunks.add(new ChunkPos(RAIL.east(x)));
        for (var chunk : chunks) level.setChunkForced(chunk.x, chunk.z, true);
        var track = AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.XO);
        for (int x = 0; x < LENGTH; x++) {
            level.setBlockAndUpdate(RAIL.east(x).below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(RAIL.east(x), track);
        }
        TrackPropagator.onRailAdded(level, RAIL, track);
        test.runAtTickTime(32, () -> {
            var first = place(level, 14);
            var near = place(level, 19);
            var far = place(level, 53);
            var hangers = List.of(first, near, far);
            test.runAtTickTime(36, () -> checkLayout(test, level, first, near, far, hangers, chunks));
        });
    }

    private static void checkLayout(GameTestHelper test, ServerLevel level, CatenaryHangerBlockEntity first,
            CatenaryHangerBlockEntity near, CatenaryHangerBlockEntity far, List<CatenaryHangerBlockEntity> hangers,
            Set<ChunkPos> chunks) {
        try (var owner = new Editor(level, "GridOwner"); var crew = new Editor(level, "GridCrew");
             var visitor = new Editor(level, "GridVisitor")) {
            var parties = OpenPACServerAPI.get(level.getServer()).getPartyManager();
            var party = parties.createPartyForOwner(owner.getGameProfile());
            party.addMember(crew.getUUID(), PartyMemberRank.MEMBER, crew.getGameProfile().getName());
            try {
                for (var hanger : hangers) {
                    for (int i = 0; i < 4; i++) test.assertTrue(hanger.adjust(true), "Could not raise a feeder");
                    test.assertTrue(hanger.headPosition().getY() - hanger.getBlockPos().getY() >= 4
                            && level.getBlockEntity(hanger.headPosition()) instanceof HangerHeadBlockEntity,
                            "Missing physically separate raised terminal block");
                }
                var fixture = new Fixture(test, first, near, far, owner, crew, visitor);
                fixture.checkRailReach();
                LogUtils.getLogger().info("RAIL_REACH_PASS {}", PROVIDER);
                fixture.checkSettings();
                LogUtils.getLogger().info("CONFIG_PERMISSIONS_PASS {}", PROVIDER);
                fixture.checkHeads();
                LogUtils.getLogger().info("RAISED_HEAD_CLAIM_PASS {}", PROVIDER);
                int eventsBefore = placementEvents;
                fixture.checkSpans();
                test.assertTrue(placementEvents == eventsBefore, "Checking or editing a span announced a block placement");
                LogUtils.getLogger().info("CROSS_CLAIM_SPAN_PASS {}", PROVIDER);
                test.succeed();
            } finally {
                parties.removePartyByOwner(owner.getUUID());
            }
        } finally {
            for (var hanger : hangers) level.removeBlock(hanger.getBlockPos(), false);
            for (int x = 0; x < LENGTH; x++) {
                level.removeBlock(RAIL.east(x), false);
                level.removeBlock(RAIL.east(x).below(), false);
            }
            for (var chunk : chunks) level.setChunkForced(chunk.x, chunk.z, false);
            finished = true;
        }
    }

    private static CatenaryHangerBlockEntity place(ServerLevel level, int offset) {
        var anchor = RAIL.east(offset).above(7);
        level.setBlockAndUpdate(anchor, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:catenary_hanger")).defaultBlockState());
        return (CatenaryHangerBlockEntity)level.getBlockEntity(anchor);
    }

    private record Fixture(GameTestHelper test, CatenaryHangerBlockEntity first, CatenaryHangerBlockEntity near,
                           CatenaryHangerBlockEntity far, Editor owner, Editor crew, Editor visitor) {
        void checkRailReach() {
            var level = test.getLevel();
            var rail = RAIL.east(39);
            var reach = owner.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
            double saved = reach.getBaseValue();
            var hangerItem = BuiltInRegistries.ITEM.get(ResourceLocation.parse("powerdock:catenary_hanger"));
            var stack = new ItemStack(hangerItem, 3);
            owner.setItemInHand(HAND, stack);
            owner.setShiftKeyDown(false);
            try {
                record Trial(int reach, int distance, boolean places) {}
                for (var trial : List.of(new Trial(5, 7, false), new Trial(60, 34, false),
                        new Trial(60, 31, true), new Trial(5, 4, true))) {
                    reach.setBaseValue(trial.reach());
                    owner.setPos(rail.getX() + .5, rail.getY() + .125 + trial.distance() - owner.getEyeHeight(), rail.getZ() + .5);
                    owner.setXRot(90);
                    owner.setYRot(0);
                    int stock = stack.getCount();
                    hangerItem.use(level, owner, HAND);
                    BlockPos placed = null;
                    for (int h = 1; h <= 8; h++) {
                        if (level.getBlockEntity(rail.above(h)) instanceof CatenaryHangerBlockEntity) placed = rail.above(h);
                    }
                    boolean expected = trial.places();
                    test.assertTrue((placed != null) == expected && stack.getCount() == stock - (expected ? 1 : 0),
                            "Wrong rail placement at distance " + trial.distance() + " with reach " + trial.reach());
                    if (placed != null) level.removeBlock(placed, false);
                }
            } finally {
                reach.setBaseValue(saved);
            }
        }

        void checkSettings() {
            var level = test.getLevel();
            int width = first.width();
            var before = first.saveWithoutMetadata(level.registryAccess());
            var menu = visitor.menu(first);
            int events = placementEvents;
            try (var protectedHead = claim(first.headPosition())) {
                test.assertTrue(!menu.clickMenuButton(visitor, 3) && !menu.clickMenuButton(visitor, 8)
                                && first.width() == width && before.getString("Support").equals(
                                first.saveWithoutMetadata(level.registryAccess()).getString("Support")),
                        "Visitor changed the width or mount after the head was claimed");
                for (var editor : List.of(owner, crew)) {
                    var allowed = editor.menu(first);
                    test.assertTrue(allowed.clickMenuButton(editor, 3) && first.width() == width + 2
                            && allowed.clickMenuButton(editor, 8) && !before.getString("Support").equals(
                            first.saveWithoutMetadata(level.registryAccess()).getString("Support")), "Owner or crew could not edit hanger");
                    test.assertTrue(allowed.clickMenuButton(editor, 14), "Could not enable feed posts");
                    test.assertTrue(allowed.clickMenuButton(editor, 2) && allowed.clickMenuButton(editor, 14) && allowed.clickMenuButton(editor, 7)
                            && first.width() == width, "Could not restore hanger");
                }
            }

            // A single AeroClaims cell at the foot leaves both the rail and the raised head public.
            if ("aeroclaims".equals(PROVIDER)) {
                var support = owner.menu(first);
                test.assertTrue(support.clickMenuButton(owner, 8) && support.clickMenuButton(owner, 8), "Could not set portal");
                var controls = visitor.menu(first);
                var foot = first.getBlockPos().atY(RAIL.getY()).south((width + 1) / 2);
                try (var protectedFoot = claim(foot)) {
                    test.assertTrue(!controls.clickMenuButton(visitor, 3) && first.width() == width,
                            "Changing width removed a mast inside a protected cell");
                    test.assertTrue(support.clickMenuButton(owner, 3) && first.width() == width + 2,
                            "Owner could not resize a portal with a claimed foot");
                    test.assertFalse(controls.clickMenuButton(visitor, 2), "Resizing moved a mast into a protected cell");
                    test.assertTrue(support.clickMenuButton(owner, 2), "Could not restore portal width");
                }
                test.assertTrue(support.clickMenuButton(owner, 7) && support.clickMenuButton(owner, 7), "Could not restore floating mount");
            }

            var pickupPos = RAIL.east(24).above(2).south(3);
            level.setBlockAndUpdate(pickupPos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:pantograph")).defaultBlockState());
            var pickup = level.getBlockEntity(pickupPos);
            try {
                checkClaimedReceiver(pickupPos);
                var open = visitor.menu(first);
                visitor.setGameMode(GameType.ADVENTURE);
                test.assertTrue(!open.clickMenuButton(visitor, 3) && !open.clickMenuButton(visitor, 8)
                        && first.width() == width, "Adventure player reconfigured a public hanger");
                var publicReceiver = visitor.receiver(pickupPos);
                draft(publicReceiver, visitor, Items.DIAMOND);
                test.assertTrue(!publicReceiver.clickMenuButton(visitor, 0) && ItemStack.parseOptional(level.registryAccess(),
                        pickup.saveWithoutMetadata(level.registryAccess()).getCompound("ReceiverFirst")).is(Items.COPPER_INGOT),
                        "Adventure player changed public receiver frequency");
                var state = level.getBlockState(pickupPos);
                visitor.setShiftKeyDown(false);
                state.useWithoutItem(level, visitor, new BlockHitResult(pickupPos.getCenter(), Direction.UP, pickupPos, false));
                test.assertTrue(!state.equals(level.getBlockState(pickupPos)), "Adventure player could not operate the pantograph");
            } finally {
                visitor.setGameMode(GameType.SURVIVAL);
                level.removeBlock(pickupPos, false);
            }
            for (String dock : List.of("power_dock", "pin_dock")) {
                level.setBlockAndUpdate(pickupPos, BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("powerdock", dock)).defaultBlockState());
                try {
                    checkClaimedReceiver(pickupPos);
                } finally {
                    level.removeBlock(pickupPos, false);
                }
            }
            LogUtils.getLogger().info("DOCK_RECEIVER_CLAIM_PASS {}", PROVIDER);
            test.assertTrue(placementEvents == events, "A settings edit broadcast a block placement");
        }

        private void checkClaimedReceiver(BlockPos pos) {
            var level = test.getLevel();
            var device = level.getBlockEntity(pos);
            boolean dock = level.getBlockState(pos).getBlock() instanceof org.cha0scollective.powerdock.PowerDockBlock;
            var receiver = visitor.receiver(pos);
            if (dock) test.assertTrue(receiver.clickMenuButton(visitor, 2), "Cannot draft toggle mode");
            draft(receiver, visitor, Items.IRON_INGOT);
            try (var protectedDevice = claim(pos)) {
                test.assertFalse(receiver.clickMenuButton(visitor, 0), "Visitor saved a protected receiver frequency");
                test.assertFalse(device.saveWithoutMetadata(level.registryAccess()).contains("ReceiverFirst"), "Denied apply changed receiver");
                test.assertFalse(device.saveWithoutMetadata(level.registryAccess()).getBoolean("ReceiverToggle"),
                        "Visitor changed receiver mode through a protected menu");
                for (var editor : List.of(owner, crew)) {
                    var allowed = editor.receiver(pos);
                    if (dock) test.assertTrue(allowed.clickMenuButton(editor, 2), "Cannot draft mode as an authorized editor");
                    var item = editor == owner ? Items.REDSTONE : Items.COPPER_INGOT;
                    draft(allowed, editor, item);
                    test.assertTrue(allowed.clickMenuButton(editor, 0) && ItemStack.parseOptional(level.registryAccess(),
                            device.saveWithoutMetadata(level.registryAccess()).getCompound("ReceiverFirst")).is(item),
                            "Authorized player could not save receiver frequency");
                    test.assertTrue(device.saveWithoutMetadata(level.registryAccess()).getBoolean("ReceiverToggle") == (dock && editor == owner),
                            "Authorized mode change did not persist");
                }
                receiver.clickMenuButton(visitor, 1);
                test.assertTrue(!receiver.clickMenuButton(visitor, 0) && ItemStack.parseOptional(level.registryAccess(),
                        device.saveWithoutMetadata(level.registryAccess()).getCompound("ReceiverFirst")).is(Items.COPPER_INGOT),
                        "Visitor cleared the saved frequency");
            }
        }

        private void draft(AbstractContainerMenu menu, Editor editor, net.minecraft.world.item.Item item) {
            menu.setCarried(new ItemStack(item));
            menu.clicked(0, 0, ClickType.PICKUP, editor);
            menu.setCarried(ItemStack.EMPTY);
        }

        void checkHeads() {
            for (boolean cord : List.of(false, true)) {
                var type = cord ? "copper_cord" : "insulated_copper_wire";
                // Start in public, change the claim, and finish at the other public terminal.
                visitor.hold(type);
                visitor.start(first, cord);
                test.assertTrue(pending(visitor), "Public feeder could not be selected with " + type);
                try (var claim = claim(first.getBlockPos())) {
                    visitor.start(near, cord);
                    test.assertTrue(wires().isEmpty() && visitor.getMainHandItem().getCount() == 64,
                            "Denied remote completion created a wire or charged stock: " + type);
                    for (var editor : List.of(owner, crew)) {
                        editor.hold(type);
                        editor.start(first, cord);
                        editor.start(near, cord);
                        var connected = wires();
                        test.assertTrue(connected.size() == 1 && (connected.getFirst() instanceof CordEntity) == cord
                                && !pending(editor) && editor.getMainHandItem().getCount() < 64,
                                "Authorized " + editor.getScoreboardName() + " failed to connect " + type);
                        var wire = connected.getFirst();
                        visitor.cut(wire);
                        test.assertTrue(!wire.isRemoved(), "Visitor cut " + type);
                        editor.cut(wire);
                        test.assertTrue(wire.isRemoved(), "Authorized player could not cut " + type);
                    }
                }
                try (var claim = claim(first.headPosition())) {
                    visitor.hold(type);
                    visitor.start(first, cord);
                    test.assertTrue(!pending(visitor) && wires().isEmpty(), "Visitor selected protected raised " + type);
                }
            }
            ordinaryDevice();
        }

        private void ordinaryDevice() {
            var level = test.getLevel();
            var pos = near.headPosition().south(2);
            var connector = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powergrid:wire_connector"));
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, connector.defaultBlockState());
            try {
                visitor.hold("insulated_copper_wire");
                visitor.start(first, false);
                try (var claim = claim(first.headPosition())) {
                    visitor.device(pos);
                    test.assertTrue(wires().isEmpty() && pending(visitor) && visitor.getMainHandItem().getCount() == 64,
                            "Finishing at a standard PG connector changed a claimed feeder");
                }
                visitor.device(pos);
                var placed = wires();
                test.assertTrue(placed.size() == 1 && !pending(visitor), "Could not finish at a public PG connector after unclaim");
                visitor.cut(placed.getFirst());
            } finally {
                level.removeBlock(pos, false);
                level.removeBlock(pos.below(), false);
            }
        }

        private boolean pending(Editor p) { return p.getMainHandItem().has(ModdedDataComponents.CONNECTION_DATA.get()); }

        private List<BaseWireEntity> wires() {
            return test.getLevel().getEntitiesOfClass(BaseWireEntity.class,
                    new AABB(first.headPosition()).minmax(new AABB(near.headPosition())).inflate(4), entity -> !entity.isRemoved());
        }

        void checkSpans() {
            var middle = RAIL.east(35);
            visitor.preview(near, far);
            test.assertTrue(visitor.hasPreview(), "Expected public span preview");
            // AeroClaims protects just the overhead conductor here. OPAC claims its whole chunk.
            var fixture = near.fixture();
            var contact = Vec3.atLowerCornerOf(near.getBlockPos()).add(fixture.wireCenter()).add(fixture.contactSpacing());
            var wireCell = BlockPos.containing(middle.getX(), contact.y, contact.z);
            try (var claim = claim(wireCell)) {
                visitor.spanClick(far);
                test.assertTrue(!near.linkedTo(far.getBlockPos()), "Visitor confirmed a preview across a new claim");
                for (var editor : List.of(owner, crew)) {
                    editor.link(test, near, far);
                    visitor.cutMenu(near);
                    test.assertTrue(near.linkedTo(far.getBlockPos()), "Visitor cut a span from the public menu");
                    var oldHead = near.headPosition();
                    test.assertTrue(!visitor.menu(near).clickMenuButton(visitor, 1)
                            && oldHead.equals(near.headPosition()), "Visitor moved a protected span");
                    for (var pos : List.of(near.getBlockPos(), near.headPosition())) {
                        var level = test.getLevel();
                        var state = level.getBlockState(pos);
                        test.assertTrue(!state.onDestroyedByPlayer(level, pos, visitor, true, state.getFluidState())
                                && near.linkedTo(far.getBlockPos()), "Breaking the public hanger removed a protected span");
                    }
                    visitor.unlink(near);
                    test.assertTrue(near.linkedTo(far.getBlockPos()), "Visitor unlinked a span across a claim");
                    editor.cutMenu(near);
                    test.assertTrue(!near.linkedTo(far.getBlockPos()), "Authorized player could not cut from the menu");
                }
                owner.link(test, first, near);
                crew.link(test, near, far);
                visitor.unlink(near);
                test.assertTrue(near.linkedTo(first.getBlockPos()) && near.linkedTo(far.getBlockPos()),
                        "Denied unlink-all partially removed the public branch");
                visitor.cutMenu(first);
                test.assertTrue(!near.linkedTo(first.getBlockPos()) && near.linkedTo(far.getBlockPos()),
                        "A claim on an unchanged branch blocked removal of a public span");
                owner.link(test, first, near);
                crew.unlink(near);
                test.assertTrue(!near.linkedTo(first.getBlockPos()) && !near.linkedTo(far.getBlockPos()), "Authorized unlink-all failed");
            }
            try (var claim = claim(far.headPosition())) {
                visitor.preview(near, far);
                visitor.spanClick(far);
                test.assertTrue(!near.linkedTo(first.getBlockPos()) && !near.linkedTo(far.getBlockPos()), "Visitor connected a claimed remote endpoint");
            }
            try (var claim = claim(middle)) {
                visitor.preview(near, far);
                visitor.spanClick(far);
                test.assertTrue(!near.linkedTo(first.getBlockPos()) && !near.linkedTo(far.getBlockPos()), "Visitor edited a protected rail route");
            }
            visitor.link(test, near, far);
            var menu = visitor.menu(near);
            test.assertTrue(menu.clickMenuButton(visitor, 6), "Could not preview public menu cut");
            try (var claim = claim(wireCell)) {
                test.assertTrue(!menu.clickMenuButton(visitor, 6) && near.linkedTo(far.getBlockPos()),
                        "A confirmed menu cut ignored a change in claims");
            }
            visitor.cutMenu(near);
            test.assertTrue(!near.linkedTo(first.getBlockPos()) && !near.linkedTo(far.getBlockPos()), "Public route did not become editable after unclaim");
        }

        private ActiveClaim claim(BlockPos pos) {
            var level = test.getLevel();
            if ("aeroclaims".equals(PROVIDER)) return Aero.claim(test, owner.getUUID(), pos);
            var claims = OpenPACServerAPI.get(level.getServer()).getServerClaimsManager();
            var dim = level.dimension().location();
            var chunk = new ChunkPos(pos);
            test.assertTrue(claims.get(dim, chunk) == null, "Expected public chunk before claim");
            claims.claim(dim, owner.getUUID(), 0, chunk.x, chunk.z, false);
            test.assertTrue(claims.get(dim, chunk).getPlayerId().equals(owner.getUUID()), "OPAC claim missing");
            return () -> claims.unclaim(dim, chunk.x, chunk.z);
        }
    }

    @FunctionalInterface
    private interface ActiveClaim extends AutoCloseable { @Override void close(); }

    private static final class Aero {
        static ActiveClaim claim(GameTestHelper test, UUID owner, BlockPos cell) {
            var level = test.getLevel();
            var data = ClaimSavedData.get(level);
            var claim = new Claim(cell, owner, new HashSet<>(Set.of(cell)), true, true, false, false);
            data.getClaims().add(claim);
            data.invalidateIndex();
            data.setDirty();
            test.assertTrue(ClaimManager.getClaimAt(level, cell) == claim, "Missing AeroClaims region");
            return () -> {
                data.getClaims().remove(claim);
                data.invalidateIndex();
                data.setDirty();
            };
        }
    }

    private static final class Editor extends ServerPlayer implements AutoCloseable {
        private final EmbeddedChannel channel;
        private BlockHitResult hit;

        Editor(ServerLevel level, String name) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), name), ClientInformation.createDefault());
            var conn = new Connection(PacketFlow.SERVERBOUND);
            channel = new EmbeddedChannel(conn);
            connection = new ServerGamePacketListenerImpl(level.getServer(), conn, this,
                    CommonListenerCookie.createInitial(getGameProfile(), false));
            NetworkRegistry.configureMockConnection(conn);
        }

        @Override public void close() { channel.finishAndReleaseAll(); }
        @Override public HitResult pick(double distance, float partialTick, boolean fluids) { return hit; }
        @Override public OptionalInt openMenu(MenuProvider provider) {
            containerMenu = provider.createMenu(1, getInventory(), this);
            return OptionalInt.of(1);
        }

        void hold(String item) {
            setItemInHand(HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:" + item)), 64));
        }

        void start(CatenaryHangerBlockEntity hanger, boolean cord) {
            setShiftKeyDown(false);
            var pos = hanger.headPosition();
            for (int i = 0; i < (cord ? 2 : 1); i++) {
                var point = Vec3.atLowerCornerOf(hanger.getBlockPos()).add(hanger.terminal(hanger.getBlockState(), i).getOrigin());
                setPos(point.x, point.y, point.z + 2);
                hit = new BlockHitResult(point, Direction.UP, pos, false);
                WireItem.useOn(this, HAND, pos, Direction.UP);
            }
        }

        void device(BlockPos pos) {
            var device = org.patryk3211.powergrid.electricity.base.IElectric.getAt(level(), pos);
            var point = Vec3.atLowerCornerOf(pos).add(device.terminal(level().getBlockState(pos), 0).getOrigin());
            setPos(point.x, point.y, point.z + 1);
            hit = new BlockHitResult(point, Direction.UP, pos, false);
            WireItem.useOn(this, HAND, pos, Direction.UP);
        }

        void cut(BaseWireEntity wire) {
            hold("wire_cutter");
            setPos(wire.getX(), wire.getY(), wire.getZ() + 1);
            interactOn(wire, HAND);
        }

        void spanClick(CatenaryHangerBlockEntity hanger) {
            var pos = hanger.headPosition();
            setPos(pos.getX(), pos.getY(), pos.getZ() + 1);
            setShiftKeyDown(true);
            hit = new BlockHitResult(pos.getCenter(), Direction.UP, pos, false);
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(this, HAND, pos, hit));
        }

        void preview(CatenaryHangerBlockEntity a, CatenaryHangerBlockEntity b) {
            hold("wire");
            spanClick(a);
            spanClick(b);
        }

        boolean hasPreview() {
            return getMainHandItem().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                    .getCompound("powerdock:CatenaryRoute").contains("Preview");
        }

        void link(GameTestHelper test, CatenaryHangerBlockEntity a, CatenaryHangerBlockEntity b) {
            preview(a, b);
            test.assertTrue(hasPreview(), "No preview for " + getScoreboardName());
            spanClick(b);
            test.assertTrue(a.linkedTo(b.getBlockPos()), "Span confirmation failed for " + getScoreboardName());
        }

        void unlink(CatenaryHangerBlockEntity hanger) {
            hold("wire");
            for (int i = 0; i < 3; i++) spanClick(hanger);
        }

        AbstractContainerMenu receiver(BlockPos pos) {
            setItemInHand(HAND, ItemStack.EMPTY);
            setShiftKeyDown(true);
            setPos(pos.getX(), pos.getY(), pos.getZ() + 1);
            containerMenu = inventoryMenu;
            level().getBlockState(pos).useWithoutItem(level(), this, new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
            if (containerMenu == inventoryMenu) throw new AssertionError("Expected receiver menu");
            return containerMenu;
        }

        AbstractContainerMenu menu(CatenaryHangerBlockEntity hanger) {
            var rail = hanger.getBlockPos().atY(RAIL.getY());
            var aim = rail.getBottomCenter().add(0, .125, 0);
            setPos(aim.x - 1.5, aim.y + .25, aim.z);
            lookAt(EntityAnchorArgument.Anchor.EYES, aim);
            setYHeadRot(getYRot());
            hit = new BlockHitResult(aim, Direction.UP, rail, false);
            setShiftKeyDown(true);
            setItemInHand(HAND, ItemStack.EMPTY);
            containerMenu = inventoryMenu;
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(this, HAND, rail, hit));
            if (containerMenu == inventoryMenu) throw new AssertionError("Expected settings at " + rail);
            containerMenu.broadcastChanges();
            return containerMenu;
        }

        void cutMenu(CatenaryHangerBlockEntity hanger) {
            var menu = menu(hanger);
            menu.clickMenuButton(this, 6);
            menu.clickMenuButton(this, 6);
        }
    }
}
