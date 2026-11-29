package org.cha0scollective.powerdock;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.QuadTransformers;
import net.neoforged.neoforge.client.model.data.ModelData;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

@EventBusSubscriber(modid = PowerDock.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SwivelSlipRingModels {
    private static ModelResourceLocation model(String side) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("powerdock", "block/slip_ring_" + side));
    }
    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event) {
        event.register(model("fixed"));
        event.register(model("rotating"));
    }
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event) {
        wrap(event, "swivel_bearing", "fixed", false);
        wrap(event, "swivel_bearing", "rotating", true);
        wrap(event, "swivel_bearing_link_block", "rotating", false);
    }
    private static void wrap(ModelEvent.ModifyBakingResult event, String blockId, String side, boolean parkedOnly) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("simulated", blockId));
        if (block.isEmpty()) return;
        var models = event.getModels();
        var overlay = models.get(model(side));
        var oriented = new EnumMap<Direction,List<BakedQuad>>(Direction.class);
        for (var state : block.get().getStateDefinition().getPossibleStates()) {
            if (!state.getValue(SwivelSlipRing.INSTALLED) || parkedOnly && !SwivelSlipRing.hasParkedPlate(state)) continue;
            var quads = oriented.computeIfAbsent(state.getValue(BlockStateProperties.FACING), facing -> {
                int x = facing == Direction.UP ? 270 : facing == Direction.DOWN ? 90 : 0;
                int y = switch (facing) { case EAST -> 90; case SOUTH -> 180; case WEST -> 270; default -> 0; };
                var transform = QuadTransformers.applying(BlockModelRotation.by(x,y).getRotation().blockCenterToCorner());
                return transform.process(overlay.getQuads(null, null, RandomSource.create(0)));
            });
            var key = BlockModelShaper.stateToModelLocation(state);
            models.computeIfPresent(key, (location, original) -> new WithPosts(original, quads));
        }
    }

    private static final class WithPosts extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> posts;
        WithPosts(BakedModel original, List<BakedQuad> posts) { super(original); this.posts = posts; }

        private List<BakedQuad> addPosts(List<BakedQuad> base, Direction side) {
            if (side != null) return base;
            var all = new ArrayList<BakedQuad>(base.size() + posts.size());
            all.addAll(base);
            all.addAll(posts);
            return all;
        }
        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return addPosts(originalModel.getQuads(state, side, random), side);
        }
        @Override public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random, ModelData data, RenderType type) {
            return addPosts(originalModel.getQuads(state, side, random, data, type), side);
        }
    }
}
