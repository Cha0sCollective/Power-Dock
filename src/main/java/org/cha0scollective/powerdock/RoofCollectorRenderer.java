package org.cha0scollective.powerdock;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Animate rigid, pixel-textured links about their authored local pivots. */
final class RoofCollectorRenderer implements BlockEntityRenderer<PantographBlockEntity> {
    private static final double PX = 1.0 / 16;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 PIVOT = new Vec3(.5, 9 * PX, .5);

    private enum Part {
        LOWER("panto_lower"), UPPER("panto_upper"), LOWER_SLIDE("panto_lower_slide"), UPPER_SLIDE("panto_upper_slide"),
        HEAD("panto_head"), SPLIT_HEAD("panto_head_split"), POLE("trolley_arm"), ROD("trolley_slide"), SHOE("trolley_shoe");
        final ModelResourceLocation model;
        Part(String path) {
            model = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(PowerDock.ID, "block/" + path));
        }
    }

    static void registerModels(ModelEvent.RegisterAdditional event) {
        for (var part : Part.values()) event.register(part.model);
    }

    @Override
    public void render(PantographBlockEntity pickup, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        var level = pickup.getLevel();
        if (level == null) return;
        var origin = Vec3.atLowerCornerOf(pickup.getBlockPos());
        var facing = pickup.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var forward = Vec3.atLowerCornerOf(facing.getNormal());
        var right = Vec3.atLowerCornerOf(facing.getClockWise().getNormal());
        boolean raised = pickup.getBlockState().getValue(CatenaryBlock.RAISED);
        boolean trolley = pickup.trolleyPoles();
        var center = pickup.base().subtract(origin).add(0, (raised ? 19 : 9) * PX, 0);
        if (!raised && !trolley) center = center.subtract(forward.scale(PX));
        var halfWidth = right.scale(CatenarySpan.HALF_SPACING);
        boolean split = false;
        var body = SableCompanion.INSTANCE.getContainingClient(pickup);
        if (raised && body != null) {
            var bodyPose = body.renderPose(partialTick);
            var contact = CatenaryWireSync.nearest(level, bodyPose.transformPosition(pickup.base()), trolley);
            if (contact != null) {
                var a = local(bodyPose, contact.head().supply()).subtract(origin);
                var b = local(bodyPose, contact.head().returnWire()).subtract(origin);
                center = a.lerp(b, .5);
                halfWidth = a.subtract(b).scale(.5);
                if (halfWidth.dot(right) < 0) halfWidth = halfWidth.reverse();
                split = !contact.span().single;
            }
        }
        var parts = new Parts(pose, buffers, light, overlay);
        var across = halfWidth.normalize();
        var along = across.cross(UP).normalize();
        var headUp = along.cross(across);
        var orientation = rotation(across, headUp, along);
        var yoke = center.subtract(headUp.scale(3 * PX));
        if (trolley) {
            for (int side = -1; side <= 1; side += 2) {
                var offset = halfWidth.scale(side);
                var root = PIVOT.add(forward.scale(3 * PX)).add(right.scale(side * 4 * PX));
                parts.member(root, center.add(offset).subtract(headUp.scale(2 * PX)), right, Part.POLE, Part.ROD, 16);
                parts.at(Part.SHOE, center.add(offset), orientation);
            }
        } else {
            var root = PIVOT.subtract(forward.scale(PX));
            var axis = yoke.subtract(root);
            var unit = axis.normalize();
            var fold = forward.subtract(unit.scale(forward.dot(unit)));
            if (fold.lengthSqr() < 1e-8) fold = UP;
            double offset = Math.sqrt(Math.max(9 * PX * PX, 169 * PX * PX - axis.lengthSqr() * .25));
            var elbow = root.lerp(yoke, .5).add(fold.normalize().scale(offset));
            parts.member(root, elbow, right, Part.LOWER, Part.LOWER_SLIDE, 13);
            parts.member(elbow, yoke, right, Part.UPPER, Part.UPPER_SLIDE, 13);
            parts.at(split ? Part.SPLIT_HEAD : Part.HEAD, center, orientation);
        }
    }

    private static Vec3 local(Pose3dc pose, Vec3 point) {
        var result = pose.transformPositionInverse(new Vector3d(point.x, point.y, point.z));
        return new Vec3(result.x, result.y, result.z);
    }

    private static Quaternionf rotation(Vec3 x, Vec3 y, Vec3 z) {
        var matrix = new Matrix3f().setColumn(0, x.toVector3f()).setColumn(1, y.toVector3f()).setColumn(2, z.toVector3f());
        return new Quaternionf().setFromNormalized(matrix);
    }

    private record Parts(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        void draw(Part part) {
            var game = Minecraft.getInstance();
            game.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.solidBlockSheet()),
                    null, game.getModelManager().getModel(part.model), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.solid());
        }

        void at(Part part, Vec3 origin, Quaternionf orientation) {
            pose.pushPose();
            pose.translate(origin.x, origin.y, origin.z);
            pose.mulPose(orientation);
            draw(part);
            pose.popPose();
        }

        void member(Vec3 start, Vec3 end, Vec3 right, Part housing, Part slide, int length) {
            var axis = end.subtract(start);
            var y = axis.normalize();
            var z = right.cross(y);
            if (z.lengthSqr() < 1e-8) z = UP.cross(y);
            z = z.normalize();
            var orientation = rotation(y.cross(z), y, z);
            at(housing, start, orientation);
            // The exposed length changes without stretching the texture.
            for (double extra = axis.length() - length * PX; extra > 1e-6; extra -= 8 * PX) {
                at(slide, start.add(y.scale((length - 8) * PX + extra)), orientation);
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox(PantographBlockEntity pickup) {
        return new AABB(pickup.getBlockPos()).inflate(3, 6, 3);
    }
}
