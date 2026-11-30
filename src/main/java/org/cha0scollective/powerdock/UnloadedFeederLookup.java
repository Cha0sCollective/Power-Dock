package org.cha0scollective.powerdock;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagType;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;

/** PG stores only a block position and terminal number. Identify a remote feeder
 * without asking the chunk provider to generate, ticket or load that position. */
@EventBusSubscriber(modid = PowerDock.ID)
final class UnloadedFeederLookup {
    private static final Map<ServerLevel, UnloadedFeederLookup> LEVELS = new IdentityHashMap<>();
    // A full chunk can become inaccessible to PG before Minecraft has saved its latest edits.
    private final Long2ObjectOpenHashMap<LevelChunk> live = new Long2ObjectOpenHashMap<>();
    private static final int MAX_SAVED_CHUNKS = 128;
    private final LinkedHashMap<ChunkPos, Set<BlockPos>> saved = new LinkedHashMap<>(16, .75f, true);

    @SubscribeEvent
    public static void loaded(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) {
            var index = LEVELS.computeIfAbsent(level, ignored -> new UnloadedFeederLookup());
            index.saved.remove(chunk.getPos());
            index.live.put(chunk.getPos().toLong(), chunk);
        }
    }

    @SubscribeEvent
    public static void unloaded(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var index = LEVELS.get(level);
            if (index != null) index.live.remove(event.getChunk().getPos().toLong());
        }
    }

    @SubscribeEvent
    public static void closed(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }

    static boolean mayBeFeeder(ServerLevel level, BlockPos pos) {
        var index = LEVELS.computeIfAbsent(level, ignored -> new UnloadedFeederLookup());
        var chunkPos = new ChunkPos(pos);
        var chunk = index.live.get(chunkPos.toLong());
        if (chunk != null) {
            var state = chunk.getBlockState(pos);
            return state.is(PowerDock.CATENARY_HANGER.get()) || state.is(PowerDock.SINGLE_HANGER.get()) || state.is(PowerDock.HANGER_HEAD.get());
        }

        var known = index.saved.get(chunkPos);
        if (known != null) return known.contains(pos);
        // Covers wires and partially selected spools saved before this mod was installed.
        // The region worker also sees writes that are queued but not yet flushed.
        var fields = new CollectFields(new FieldSelector(ListTag.TYPE, "block_entities")) {
            @Override public EntryResult visitEntry(TagType<?> type, String name) {
                // Skip inventories and mod-specific payloads inside the block-entity list.
                if (depth() > 1 && !(type == StringTag.TYPE && name.equals("id"))
                        && !(type == IntTag.TYPE && (name.equals("x") || name.equals("y") || name.equals("z")))) {
                    return EntryResult.SKIP;
                }
                return super.visitEntry(type, name);
            }
        };
        try {
            level.getChunkSource().chunkScanner().scanChunk(chunkPos, fields).join();
        } catch (CompletionException ex) {
            LogUtils.getLogger().warn("Could not read wire endpoint chunk {}", chunkPos, ex);
            return true;
        }
        if (!(fields.getResult() instanceof CompoundTag data) || !data.contains("block_entities", Tag.TAG_LIST)) return true;
        var feeders = new HashSet<BlockPos>();
        var entries = data.getList("block_entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            String id = entry.getString("id");
            if (id.equals("powerdock:catenary_hanger") || id.equals("powerdock:catenary_hanger_head")) {
                feeders.add(new BlockPos(entry.getInt("x"), entry.getInt("y"), entry.getInt("z")));
            }
        }
        index.saved.put(chunkPos, Set.copyOf(feeders));
        if (index.saved.size() > MAX_SAVED_CHUNKS) index.saved.pollFirstEntry();
        return feeders.contains(pos);
    }
}
