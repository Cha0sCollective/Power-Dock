package org.cha0scollective.powerdock.gametest;

import com.mapter.aeroclaims.claim.Claim;
import com.mapter.aeroclaims.claim.ClaimManager;
import com.mapter.aeroclaims.claim.ClaimSavedData;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.CatenaryHangerBlockEntity;
import org.cha0scollective.powerdock.ClippedLeadEntity;
import xaero.pac.common.parties.party.member.PartyMemberRank;
import xaero.pac.common.server.api.OpenPACServerAPI;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@EventBusSubscriber(modid = "powerdock_tests")
@GameTestHolder("powerdock_tests")
@PrefixGameTestTemplate(false)
public final class ClippedLeadClaimGameTest {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final String PROVIDER = System.getProperty("powerdock.test.clippedLeadClaim");
    private static boolean finished;
    private static int ticks;
    private static int placementEvents;

    @SubscribeEvent
    public static void countPlacement(BlockEvent.EntityPlaceEvent event) {
        if (PROVIDER != null && event.getEntity() instanceof ServerPlayer) placementEvents++;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (PROVIDER == null) return;
        var server = event.getServer();
        if (++ticks == 20) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPosition(new Vec3(160, 80, 160)), "test runall");
        }
        if (finished || ticks > 400) server.halt(false);
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void clippedLeadPermissions(GameTestHelper test) {
        var level = test.getLevel();
        // The left mast is in the neighbouring chunk. Both chunks are loaded throughout the test.
        var anchor = new BlockPos(337, 99, 344);
        var mastChunk = new ChunkPos(anchor.west(4));
        var headChunk = new ChunkPos(anchor);
        for (var chunk : List.of(mastChunk, headChunk)) level.setChunkForced(chunk.x, chunk.z, true);
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("powerdock:catenary_hanger"));
        level.setBlockAndUpdate(anchor, block.defaultBlockState());
        var hanger = (CatenaryHangerBlockEntity) level.getBlockEntity(anchor);
        var data = hanger.saveWithoutMetadata(level.registryAccess());
        var mount = new CompoundTag();
        mount.putDouble("X", .5);
        mount.putDouble("Y", -7);
        mount.putDouble("Z", .5);
        data.put("Mount", mount);
        data.putString("Support", "PORTAL");
        data.putInt("SupportSide", -1);
        hanger.loadWithComponents(data, level.registryAccess());
        test.runAfterDelay(12, () -> {
            var owner = player(level, "FeederOwner");
            var worker = player(level, "FeederCrew");
            var visitor = player(level, "YardVisitor");
            var api = OpenPACServerAPI.get(level.getServer());
            var party = api.getPartyManager().createPartyForOwner(owner.getGameProfile());
            party.addMember(worker.getUUID(), PartyMemberRank.MEMBER, worker.getGameProfile().getName());
            var dim = level.dimension().location();
            // The claim belongs to only one provider. AeroClaims uses OPAC for party membership.
            try {
                ActiveClaim active;
                if ("opac".equals(PROVIDER)) {
                    var claims = api.getServerClaimsManager();
                    for (var chunk : List.of(mastChunk, headChunk)) {
                        test.assertTrue(claims.get(dim, chunk) == null, "Expected an unclaimed test chunk");
                        claims.claim(dim, owner.getUUID(), 0, chunk.x, chunk.z, false);
                        test.assertTrue(claims.get(dim, chunk).getPlayerId().equals(owner.getUUID()), "Missing OPAC claim");
                    }
                    active = new ActiveClaim(() -> claims.unclaim(dim, headChunk.x, headChunk.z),
                            () -> {
                                if (claims.get(dim, headChunk) != null) claims.unclaim(dim, headChunk.x, headChunk.z);
                                claims.unclaim(dim, mastChunk.x, mastChunk.z);
                            });
                } else {
                    active = AeroClaims.claim(test, anchor, owner.getUUID());
                }
                try {
                    var fixture = new Wiring(test, hanger);
                    fixture.checkFitting(owner);
                    fixture.install(visitor, false);
                    for (var editor : List.of(owner, worker)) {
                        for (var method : Removal.values()) {
                            var lead = fixture.install(editor, true);
                            fixture.install(visitor, false); // The second terminal is still available.
                            fixture.remove(visitor, lead, method, false);
                            fixture.remove(editor, lead, method, true);
                        }
                        LogUtils.getLogger().info("{} installed and removed leads with wrench and cutters. Visitor edits were denied.",
                                editor.getGameProfile().getName());
                    }
                    active.releaseHead.run();
                    // Leave only the far mast protected, then operate the lead near the public head.
                    var lead = fixture.install(owner, true);
                    fixture.install(visitor, false);
                    var state = level.getBlockState(anchor);
                    int events = placementEvents;
                    test.assertFalse(state.onDestroyedByPlayer(level, anchor, visitor, true, state.getFluidState()),
                            "A hanger break would remove a lead inside the far claim");
                    test.assertTrue(!lead.isRemoved() && level.getBlockEntity(anchor) == hanger
                            && placementEvents == events, "Denied break changed a lead, hanger, or block placement count");
                    fixture.remove(visitor, lead, Removal.ENTITY_CUTTERS, false);
                    fixture.remove(worker, lead, Removal.CUTTERS, true);
                    LogUtils.getLogger().info("Far mast claim enforced with the hanger head outside the claim.");
                } finally {
                    active.releaseAll.run();
                }
                var unclaimed = new Wiring(test, hanger);
                unclaimed.remove(visitor, unclaimed.install(visitor, true), Removal.CUTTERS, true);
                LogUtils.getLogger().info("CLIPPED_REFUND_AND_EVENTS_PASS {}", PROVIDER);
                test.succeed();
                LogUtils.getLogger().info("CLIPPED_LEAD_CLAIM_PASS {}", PROVIDER);
            } finally {
                api.getPartyManager().removePartyByOwner(owner.getUUID());
                level.removeBlock(anchor, false);
                for (var chunk : List.of(mastChunk, headChunk)) level.setChunkForced(chunk.x, chunk.z, false);
                finished = true;
            }
        });
    }

    private record ActiveClaim(Runnable releaseHead, Runnable releaseAll) {}

    // Keep this class separate so the OPAC test can run without an AeroClaims jar on the server.
    private static final class AeroClaims {
        static ActiveClaim claim(GameTestHelper test, BlockPos anchor, UUID owner) {
            var level = test.getLevel();
            var cells = new HashSet<BlockPos>();
            for (var pos : BlockPos.betweenClosed(anchor.offset(-6, -8, -1), anchor.offset(6, 3, 1))) {
                cells.add(pos.immutable());
            }
            var claim = new Claim(anchor, owner, cells, true, true, false, false);
            var data = ClaimSavedData.get(level);
            data.getClaims().add(claim);
            data.setDirty();
            data.invalidateIndex();
            test.assertTrue(ClaimManager.getClaimAt(level, anchor.west(4)) == claim, "Missing AeroClaims mast claim");
            return new ActiveClaim(() -> {
                claim.getClaimedBlocks().removeIf(pos -> pos.getX() >= (anchor.getX() & ~15));
                data.invalidateIndex();
                data.setDirty();
            }, () -> {
                data.getClaims().remove(claim);
                data.setDirty();
                data.invalidateIndex();
            });
        }
    }

    private enum Removal { WRENCH, CUTTERS, ENTITY_CUTTERS }

    private record Wiring(GameTestHelper test, CatenaryHangerBlockEntity hanger) {
        private static final Item COPPER = item("powergrid:insulated_copper_wire");

        private ListTag leads() {
            return hanger.saveWithoutMetadata(test.getLevel().registryAccess()).getList("ClippedFeedWires", Tag.TAG_COMPOUND);
        }

        private Vec3 beam() {
            return hanger.fixture().crossbeamCenter().add(Vec3.atLowerCornerOf(hanger.getBlockPos()));
        }

        private void checkFitting(ServerPlayer player) {
            var point = beam().add(-4, -3, 0);
            var connector = item("powergrid:wire_connector");
            player.setItemInHand(HAND, new ItemStack(connector, 2));
            player.setShiftKeyDown(false);
            aim(player, point);
            int beforeInstall = placementEvents;
            click(player);
            test.assertTrue(placementEvents > beforeInstall, "Installing a fitting did not notify placement listeners");
            test.assertTrue(player.getMainHandItem().getCount() == 1 && fittingCount() == 1,
                    "Could not install a PG connector on the mast");
            player.setItemInHand(HAND, new ItemStack(item("create:wrench")));
            player.setShiftKeyDown(true);
            int stock = player.getInventory().countItem(connector);
            int events = placementEvents;
            click(player);
            test.assertTrue(fittingCount() == 0 && player.getInventory().countItem(connector) == stock + 1
                            && placementEvents == events, "Wrenching a fitting must return one connector without a placement event");
        }

        private int fittingCount() {
            return hanger.saveWithoutMetadata(test.getLevel().registryAccess()).getList("TubeConnectors", Tag.TAG_COMPOUND).size();
        }

        private ClippedLeadEntity install(ServerPlayer player, boolean allowed) {
            var before = leads().copy();
            var stack = new ItemStack(COPPER, 64);
            aim(player, beam().add(-4, -3, 0));
            player.setShiftKeyDown(true);
            player.setItemInHand(HAND, stack);
            click(player);
            var after = leads();
            if (!allowed) {
                test.assertTrue(before.equals(after) && stack.getCount() == 64, "Visitor changed the saved leads or paid wire");
                return null;
            }
            test.assertTrue(after.size() == 1 && before.isEmpty(), "Authorized player could not install a lead");
            var lead = (ClippedLeadEntity)test.getLevel().getEntity(after.getCompound(0).getUUID("Wire"));
            test.assertTrue(lead != null && lead.getWire() != null && 64 - stack.getCount() == lead.getWireCount(),
                    "Installed lead did not conduct or charge the expected wire");
            return lead;
        }

        private void remove(ServerPlayer player, ClippedLeadEntity lead, Removal method, boolean allowed) {
            var tool = new ItemStack(item(method == Removal.WRENCH ? "create:wrench" : "powergrid:wire_cutter"));
            player.setItemInHand(HAND, tool);
            player.setShiftKeyDown(method == Removal.WRENCH);
            aim(player, beam().add(-1.8, .25 + 1.0 / 16, 0));
            var before = leads().copy();
            int stock = copperStock(player);
            int cost = lead.getWireCount();
            int events = placementEvents;
            if (method == Removal.ENTITY_CUTTERS) player.interactOn(lead, HAND);
            else click(player);
            test.assertTrue(placementEvents == events, "Wire removal published a placement event: " + method);
            if (allowed) {
                test.assertTrue(leads().isEmpty() && lead.isRemoved() && copperStock(player) - stock == cost,
                        "Expected one complete refund on authorized " + method);
            } else {
                test.assertTrue(before.equals(leads()) && !lead.isRemoved() && lead.getWire() != null
                                && copperStock(player) == stock && tool.getDamageValue() == 0,
                        "Denied " + method + " changed the conductor, refund or tool");
            }
        }

        private int copperStock(ServerPlayer player) {
            var drops = test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(hanger.getBlockPos()).inflate(3));
            return player.getInventory().countItem(COPPER) + drops.stream().map(ItemEntity::getItem)
                    .filter(stack -> stack.is(COPPER)).mapToInt(ItemStack::getCount).sum();
        }
    }

    private static void aim(ServerPlayer player, Vec3 target) {
        player.setPos(target.x, target.y - player.getEyeHeight(), target.z + 2);
        player.setYRot(180);
        player.setXRot(0);
    }

    private static void click(ServerPlayer player) {
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, HAND));
    }

    private static Item item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }

    private static ServerPlayer player(ServerLevel level, String name) {
        var profile = new GameProfile(UUID.randomUUID(), name);
        var p = new ServerPlayer(level.getServer(), level, profile, ClientInformation.createDefault());
        p.connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND),
                p, CommonListenerCookie.createInitial(profile, false));
        return p;
    }
}
