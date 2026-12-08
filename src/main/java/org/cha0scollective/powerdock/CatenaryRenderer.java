package org.cha0scollective.powerdock;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = PowerDock.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class CatenaryRenderer {
    private static final RenderType SOLID =
            RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(PowerDock.ID, "textures/block/catenary_solid.png"));
    private static final int COPPER = 0xFFA76548;
    private static final int INSULATED_COPPER = 0xFF42423F;

    private static final ModelResourceLocation STEADY_ARM = hardwareModel("single_wire_arm");
    private static final ModelResourceLocation ARM_ON_EXISTING_BEAM = hardwareModel("single_wire_arm_legacy");
    private static final ModelResourceLocation TWIN_WIRE_DROP = hardwareModel("twin_wire_drop");

    private static ModelResourceLocation hardwareModel(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(PowerDock.ID, "block/" + name));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        RoofCollectorRenderer.registerModels(event);
        event.register(STEADY_ARM);
        event.register(ARM_ON_EXISTING_BEAM);
        event.register(TWIN_WIRE_DROP);
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PowerDock.CLIPPED_LEAD.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerBlockEntityRenderer(PowerDock.CATENARY_HANGER_ENTITY.get(), unused -> new Hanger());
        event.registerBlockEntityRenderer(PowerDock.PANTOGRAPH_ENTITY.get(), unused -> new RoofCollectorRenderer());
    }

    private static final class Hanger implements BlockEntityRenderer<CatenaryHangerBlockEntity> {
        @Override
        public void render(CatenaryHangerBlockEntity hanger, float partialTick, PoseStack pose,
                           MultiBufferSource buffers, int light, int overlay) {
            var out = beams(pose, buffers, light, overlay);
            var frame = hanger.frame();
            var arm = frame == null ? null : frame.steadyArmModel;
            boolean distant = false;
            if (frame != null && hanger.getBlockState().getValue(CatenaryBlock.TRACK_ALIGNED)) {
                var pos = hanger.getBlockPos();
                var contact = arm != null ? arm.contact() : frame.twinDrops.left();
                var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                distant = camera.distanceToSqr(pos.getX() + contact.x, pos.getY() + contact.y, pos.getZ() + contact.z) > 24 * 24;
            }
            if (frame != null) {
                var material = hanger.mountMaterial();
                var mesh = FRAME_MESHES.get(frame);
                if (mesh == null || mesh.material != material) {
                    mesh = new HangerFrameMesh(frame, material, hanger.getLevel(), hanger.getBlockPos());
                    FRAME_MESHES.put(frame, mesh);
                }
                mesh.render(out);
                if (distant) DISTANT_HEADS.computeIfAbsent(frame, HangerFrameMesh::distantHead).render(out);
                else drawHardware(out, frame);
                FrameSelection.renderConnectors(hanger,pose,buffers,light,overlay);
            }
            var mount = hanger.mount();
            if ((!distant || arm == null) && mount != null && hanger.getBlockState().getValue(CatenaryBlock.TRACK_ALIGNED)) {
                var renderer = Minecraft.getInstance().getBlockRenderer();
                var state = hanger.getBlockState().getBlock().defaultBlockState();
                var housing = frame.housing;
                pose.pushPose();
                pose.translate(housing.x, housing.y, housing.z);
                pose.mulPose(Axis.YP.rotation((float) mount.yaw));
                pose.translate(-0.5, 0, -0.5);
                renderer.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.solidBlockSheet()),
                        state, renderer.getBlockModel(state), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.solid());
                pose.popPose();
            }
        }

        @Override public int getViewDistance() { return 96; }

        @Override
        public AABB getRenderBoundingBox(CatenaryHangerBlockEntity hanger) {
            return new AABB(hanger.getBlockPos()).inflate(17, 24, 17);
        }
    }

    @EventBusSubscriber(modid = PowerDock.ID, value = Dist.CLIENT)
    static final class OverheadWires {
        private static final Map<CatenarySpan, WireMesh> MESHES = new WeakHashMap<>();

        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
            var game = Minecraft.getInstance();
            var level = game.level;
            if (level == null) return;
            var camera = event.getCamera().getPosition();
            var pose = event.getPoseStack();
            var buffers = game.renderBuffers().bufferSource();
            for (var span : CatenaryWireSync.visible(level)) {
                if (!event.getFrustum().isVisible(span.renderBounds)) continue;
                var origin = Vec3.atLowerCornerOf(span.origin());
                var offset = origin.subtract(camera);
                pose.pushPose();
                pose.translate(offset.x, offset.y, offset.z);
                var lightPos = BlockPos.containing(span.points.get(span.points.size() / 2).center());
                int light = LevelRenderer.getLightColor(level, lightPos);
                MESHES.computeIfAbsent(span, wire -> WireMesh.build(wire, origin))
                        .render(beams(pose, buffers, light, OverlayTexture.NO_OVERLAY));
                pose.popPose();
            }
        }
    }

    static Beams beams(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        return new Beams(buffers, pose, light, overlay);
    }

    private static final Map<HangerFrame, HangerFrameMesh> DISTANT_HEADS = new WeakHashMap<>();
    private static final Map<HangerFrame, HangerFrameMesh> FRAME_MESHES = new WeakHashMap<>();

    @SubscribeEvent
    public static void modelsBaked(ModelEvent.BakingCompleted event) {
        FRAME_MESHES.clear();
        DISTANT_HEADS.clear();
    }

    static void drawFrame(Beams out, HangerFrame frame) {
        FRAME_MESHES.computeIfAbsent(frame, HangerFrameMesh::new).render(out);
        drawHardware(out, frame);
    }

    private static void drawHardware(Beams out, HangerFrame frame) {
        var arm = frame.steadyArmModel;
        if (arm != null) {
            out.modelAt(arm.channel() ? STEADY_ARM : ARM_ON_EXISTING_BEAM, arm.contact(), arm.outward(), .5);
        } else {
            var drops = frame.twinDrops;
            out.modelAt(TWIN_WIRE_DROP, drops.left(), drops.outward(), 0);
            out.modelAt(TWIN_WIRE_DROP, drops.right(), drops.outward(), 0);
        }
    }

    @FunctionalInterface
    private interface Face {
        void add(Vec3 normal, Vec3 first, Vec3 second, Vec3 third, Vec3 fourth);
    }

    private static void beamFaces(Vec3 first, Vec3 second, double width, Face output) {
        var axis = second.subtract(first).normalize();
        if (axis.lengthSqr() < 1e-8) return;
        var lateral = axis.cross(Math.abs(axis.y) > 0.85 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        var up = axis.cross(lateral);
        var a = lateral.add(up).scale(width);
        var b = lateral.subtract(up).scale(width);
        var corners = new Vec3[]{a, b, a.scale(-1), b.scale(-1)};
        for (int i = 0; i < 4; i++) {
            var p = corners[i];
            var q = corners[(i + 1) % 4];
            output.add(p.add(q).normalize(), first.add(p), first.add(q), second.add(q), second.add(p));
        }
    }

    private static final class WireMesh {
        private final float[] data;
        private final int[] colors;
        private int used;

        private WireMesh(int faces) {
            data = new float[faces * 15];
            colors = new int[faces];
        }

        static WireMesh build(CatenarySpan span, Vec3 origin) {
            var mesh = new WireMesh(8 * (span.points.size() - 1 + 3 * ((span.crossoverAtStart ? 1 : 0) + (span.crossoverAtEnd ? 1 : 0))));
            for (int i = 1; i < span.points.size(); i++) {
                var a = span.points.get(i - 1);
                var b = span.points.get(i);
                if (span.single) {
                    mesh.wire(a.center().subtract(origin), b.center().subtract(origin), COPPER);
                    continue;
                }
                var first = i == 1 && span.crossoverAtStart ? mesh.crossover(a, b, origin) : a;
                var last = i == span.points.size() - 1 && span.crossoverAtEnd ? mesh.crossover(b, a, origin) : b;
                mesh.wire(first.supply().subtract(origin), last.supply().subtract(origin), COPPER);
                mesh.wire(first.returnWire().subtract(origin), last.returnWire().subtract(origin), COPPER);
            }
            return mesh;
        }

        private CatenarySpan.Head crossover(CatenarySpan.Head joint, CatenarySpan.Head neighbour, Vec3 origin) {
            var trim = joint.crossoverTrim(neighbour);
            bridge(trim.supply().subtract(origin), joint.returnWire().subtract(origin), CatenarySpan.SUPPLY_BRIDGE_HEIGHT);
            bridge(trim.returnWire().subtract(origin), joint.supply().subtract(origin), CatenarySpan.RETURN_BRIDGE_HEIGHT);
            return trim;
        }

        private void bridge(Vec3 from, Vec3 to, double clearance) {
            var highFrom = from.add(0, clearance, 0);
            var highTo = to.add(0, clearance, 0);
            wire(from, highFrom, INSULATED_COPPER);
            wire(highFrom, highTo, INSULATED_COPPER);
            wire(highTo, to, INSULATED_COPPER);
        }

        private void wire(Vec3 from, Vec3 to, int color) {
            beamFaces(from, to, 0.03125, (normal, a, b, c, d) -> face(normal, a, b, c, d, color));
        }

        private void face(Vec3 normal, Vec3 first, Vec3 second, Vec3 third, Vec3 fourth, int color) {
            colors[used / 15] = color;
            vector(normal);
            vector(first);
            vector(second);
            vector(third);
            vector(fourth);
        }

        private void vector(Vec3 value) {
            data[used++] = (float) value.x;
            data[used++] = (float) value.y;
            data[used++] = (float) value.z;
        }

        void render(Beams out) {
            out.begin(SOLID);
            for (int offset = 0; offset < used; offset += 15) {
                out.normal(data[offset], data[offset + 1], data[offset + 2]);
                for (int i = offset + 3; i < offset + 15; i += 3) {
                    out.vertex(data[i], data[i + 1], data[i + 2], colors[offset / 15]);
                }
            }
        }
    }

    static final class Beams {
        private final MultiBufferSource buffers;
        private VertexConsumer buffer;
        private final PoseStack.Pose pose;
        private final PoseStack stack;
        private final int light;
        private final int overlay;
        private final Vector3f position = new Vector3f();
        private final Vector3f faceNormal = new Vector3f();

        Beams(MultiBufferSource buffers, PoseStack stack, int light, int overlay) {
            this.buffers = buffers;
            this.stack = stack;
            this.pose = stack.last();
            this.light = light;
            this.overlay = overlay;
        }

        private void modelAt(ModelResourceLocation model, Vec3 contact, Vec3 outward, double modelContactX) {
            var game = Minecraft.getInstance();
            stack.pushPose();
            stack.translate(contact.x, contact.y, contact.z);
            stack.mulPose(Axis.YP.rotation((float) Math.atan2(-outward.z, outward.x)));
            stack.translate(-modelContactX, -HangerFixture.FIXTURE_LIFT, -.5);
            game.getBlockRenderer().getModelRenderer().renderModel(stack.last(), buffers.getBuffer(Sheets.solidBlockSheet()),
                    null, game.getModelManager().getModel(model), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.solid());
            stack.popPose();
        }

        void begin(RenderType type) {
            buffer = buffers.getBuffer(type);
        }

        void beam(Vec3 first, Vec3 second, double width, int color) {
            begin(SOLID);
            beamFaces(first, second, width, (normal, a, b, c, d) -> {
                normal((float) normal.x, (float) normal.y, (float) normal.z);
                vertex(a, color);
                vertex(b, color);
                vertex(c, color);
                vertex(d, color);
            });
        }

        void normal(float x, float y, float z) {
            pose.transformNormal(x, y, z, faceNormal);
        }

        private void vertex(Vec3 value, int color) {
            vertex((float) value.x, (float) value.y, (float) value.z, color);
        }

        private void vertex(float x, float y, float z, int color) {
            vertex(x, y, z, color, 0.5f, 0.5f);
        }

        void vertex(float x, float y, float z, int color, float u, float v) {
            pose.pose().transformPosition(x, y, z, position);
            buffer.addVertex(position.x, position.y, position.z, color, u, v, overlay, light,
                    faceNormal.x, faceNormal.y, faceNormal.z);
        }
    }
}
