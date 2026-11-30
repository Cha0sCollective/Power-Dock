package org.cha0scollective.powerdock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** A surface swatch for each side of a block, resolved when the hanger mesh is baked. */
final class MountTexture {
    record Face(TextureAtlasSprite sprite, RenderType layer, int tint, boolean keepEdges) {}
    private final Face[] faces = new Face[6];

    MountTexture(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        var game = Minecraft.getInstance();
        var model = game.getBlockRenderer().getBlockModel(state);
        var random = RandomSource.create();
        long seed = state.getSeed(pos);
        random.setSeed(seed);
        var data = ModelData.EMPTY;
        var layers = model.getRenderTypes(state, random, data);
        var fallback = new Face(model.getParticleIcon(data), Sheets.cutoutBlockSheet(), -1, true);
        for (var side : Direction.values()) {
            var face = fallback;
            for (var layer : layers) {
                random.setSeed(seed);
                var quads = model.getQuads(state, side, random, data, layer);
                random.setSeed(seed);
                var quad = quads.isEmpty() ? model.getQuads(state, null, random, data, layer).stream()
                        .filter(q -> q.getDirection() == side).findFirst().orElse(null) : quads.getFirst();
                if (quad == null) continue;
                int tint = quad.isTinted() ? game.getBlockColors().getColor(state, level, pos, quad.getTintIndex()) : -1;
                face = new Face(quad.getSprite(), RenderTypeHelper.getEntityRenderType(layer, false), tint | 0xff000000,
                        layer != RenderType.solid());
                break;
            }
            faces[side.ordinal()] = face;
        }
    }

    Face face(Vec3 normal) {
        return faces[Direction.getNearest(normal.x, normal.y, normal.z).ordinal()];
    }
}
