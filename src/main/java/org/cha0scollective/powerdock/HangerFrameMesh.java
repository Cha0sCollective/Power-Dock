package org.cha0scollective.powerdock;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pixel-mapped faces of a stationary steel fixture, baked once for each layout. */
final class HangerFrameMesh {
    private static final RenderType SURFACE = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(PowerDock.ID, "textures/block/catenary_steelwork.png"));
    private static final int PIXELS_PER_BLOCK = 16;
    private static final int TILE_HEIGHT = 64;
    private static final int MATERIAL_WIDTH = 64;
    private static final int SHEET_WIDTH = 1024;
    private static final double JOINT_CLEARANCE = 1.0 / 1024;
    private static final RenderType INSULATION = RenderType.entityCutoutNoCull(
            ResourceLocation.parse("powergrid:textures/special/insulated_wire.png"));
    private final List<Quad> jackets = new ArrayList<>();
    private final List<Quad> faces = new ArrayList<>();
    private final Map<MountTexture.Face, List<Quad>> copied = new LinkedHashMap<>();
    private MountTexture texture;
    final Block material;

    // Each 64-pixel column group contains strips one through ten texels wide.
    // Length still tiles at 16 texels per block, including on adjustable mounts.
    private enum Surface {
        FLANGE, WEB, BRACE, PLATE, FASTENER, PORCELAIN, COPPER, CUT_END,
        PLATE_FACE, FASTENER_FACE, PORCELAIN_RIM, JACKET, COMPOSITE, COPIED;

        static Surface of(HangerFrame.Member part) {
            var id = part.id();
            if (id.endsWith("/web")) return WEB;
            return switch (part.color()) {
                case HangerFrame.EDGE -> BRACE;
                case HangerFrame.STEEL -> id.startsWith("tie-") || id.endsWith("-strut") || id.contains("/strap-")
                        ? BRACE : FLANGE;
                case HangerFrame.PLATE -> PLATE;
                case HangerFrame.BOLT -> FASTENER;
                case HangerFrame.COMPOSITE -> COMPOSITE;
                case HangerFrame.CERAMIC -> PORCELAIN;
                case HangerFrame.COPPER -> COPPER;
                case ClippedRoute.INSULATION -> JACKET;
                default -> FLANGE;
            };
        }

        Surface end() {
            return switch (this) {
                case FLANGE, WEB, BRACE -> CUT_END;
                case PLATE -> PLATE_FACE;
                case FASTENER -> FASTENER_FACE;
                case PORCELAIN -> PORCELAIN_RIM;
                default -> this;
            };
        }
    }

    private HangerFrameMesh() { material = Blocks.AIR; }

    static HangerFrameMesh distantHead(HangerFrame frame) {
        var pieces = new ArrayList<>(frame.members.subList(frame.firstBakedMember(), frame.endBakedMember()));
        if (frame.steadyArmModel != null) frame.addTerminalShoe(pieces);
        var mesh = new HangerFrameMesh();
        for (var piece : pieces) mesh.addMember(piece, Surface.of(piece));
        return mesh;
    }

    HangerFrameMesh(HangerFrame frame) {
        this(frame, Blocks.AIR, null, BlockPos.ZERO);
    }

    HangerFrameMesh(HangerFrame frame, Block material, BlockAndTintGetter level, BlockPos pos) {
        this.material = material;
        if (material != Blocks.AIR && !frame.mountMembers.isEmpty()) texture = new MountTexture(material.defaultBlockState(), level, pos);
        int start = frame.firstBakedMember(), end = frame.endBakedMember();
        for (int i = 0; i < frame.members.size(); i++) {
            if (i >= start && i < end) continue;
            var piece = frame.members.get(i);
            boolean surface = texture != null && i >= frame.firstMountMember
                    && i < frame.firstMountMember + frame.mountMembers.size() && piece.color() != HangerFrame.BOLT;
            addMember(piece, surface ? Surface.COPIED : Surface.of(piece));
        }
    }

    private void addMember(HangerFrame.Member member, Surface surface) {
        var end = surface.end();
        // These pieces overlap at the joints. Give their visible sides distinct
        // planes without moving the fittings or changing the texture scale.
        double inset = switch (member.id()) {
            case "housing-clamp", "through-bolt" -> JOINT_CLEARANCE;
            case "housing-neck" -> 2 * JOINT_CLEARANCE;
            default -> 0;
        };
        double u = 1 - inset / member.halfU();
        double v = 1 - inset / member.halfV();
        var a = member.point(-u, -v, 0);
        var b = member.point(u, -v, 0);
        var c = member.point(u, v, 0);
        var d = member.point(-u, v, 0);
        var travel = member.axis().scale(member.length());
        double width = 2 * member.halfU();
        double depth = 2 * member.halfV();
        quad(end, member.axis().scale(-1), d, c, b, a, width, depth);
        quad(end, member.axis(), a.add(travel), b.add(travel), c.add(travel), d.add(travel), width, depth);
        side(surface, member.v().scale(-1), a, b, width, member);
        side(surface, member.u(), b, c, depth, member);
        side(surface, member.v(), c, d, width, member);
        side(surface, member.u().scale(-1), d, a, depth, member);
    }

    private void side(Surface surface, Vec3 normal, Vec3 left, Vec3 right, double width, HangerFrame.Member member) {
        double repeat = surface == Surface.COPIED ? 1 : (double) TILE_HEIGHT / PIXELS_PER_BLOCK;
        for (double start = 0; start < member.length(); start += repeat) {
            double end = Math.min(member.length(), start + repeat);
            var low = member.axis().scale(start);
            var high = member.axis().scale(end);
            quad(surface, normal, left.add(low), right.add(low), right.add(high), left.add(high), width, end - start);
        }
    }

    private void quad(Surface surface, Vec3 normal, Vec3 a, Vec3 b, Vec3 c, Vec3 d, double width, double height) {
        if (surface == Surface.COPIED) {
            copyFace(normal, a, b, d, width, height);
            return;
        }
        if (surface == Surface.JACKET) {
            jackets.add(new Quad(normal,a,b,c,d,0,(float)width,0,(float)height,false));
            return;
        }
        int pixels = Math.clamp((int) Math.round(width * PIXELS_PER_BLOCK), 1, 10);
        int column = MATERIAL_WIDTH * surface.ordinal() + pixels * (pixels - 1) / 2;
        faces.add(new Quad(normal, a, b, c, d, (float) column / SHEET_WIDTH,
                (float) (column + pixels) / SHEET_WIDTH, 0, (float) (height * PIXELS_PER_BLOCK / TILE_HEIGHT), false));
    }

    private void copyFace(Vec3 normal, Vec3 a, Vec3 b, Vec3 d, double width, double height) {
        var side = Direction.getNearest(normal.x, normal.y, normal.z);
        var face = texture.face(normal);
        var sprite = face.sprite();
        var quads = copied.computeIfAbsent(face, unused -> new ArrayList<>());
        var across = b.subtract(a);
        var down = d.subtract(a);
        // Orient bricks, grain and other directional patterns like the corresponding block face.
        var right = switch (side) {
            case NORTH -> Direction.WEST;
            case EAST -> Direction.NORTH;
            case WEST -> Direction.SOUTH;
            default -> Direction.EAST;
        };
        var bottom = side == Direction.UP ? Direction.SOUTH : side == Direction.DOWN ? Direction.NORTH : Direction.DOWN;
        var u = Vec3.atLowerCornerOf(right.getNormal());
        var v = Vec3.atLowerCornerOf(bottom.getNormal());
        var s = across.normalize();
        var t = down.normalize();
        boolean swap = Math.abs(s.dot(v)) + Math.abs(t.dot(u)) > Math.abs(s.dot(u)) + Math.abs(t.dot(v));
        boolean flipS = s.dot(swap ? v : u) < 0;
        boolean flipT = t.dot(swap ? u : v) < 0;
        // Crop from both ends for glass and cutouts. A centered strip can be entirely transparent.
        int columns = face.keepEdges() && width < .9999 ? 2 : 1;
        int rows = face.keepEdges() && height < .9999 ? 2 : 1;
        for (int x = 0; x < columns; x++) {
            double left = (double)x / columns, rightEdge = (double)(x + 1) / columns;
            var start = a.add(across.scale(left));
            var end = a.add(across.scale(rightEdge));
            float s0 = cropCoordinate(left, width, columns, x, flipS);
            float s1 = cropCoordinate(rightEdge, width, columns, x, flipS);
            for (int y = 0; y < rows; y++) {
                double top = (double)y / rows, base = (double)(y + 1) / rows;
                var offset = down.scale(top);
                var next = down.scale(base);
                float t0 = cropCoordinate(top, height, rows, y, flipT);
                float t1 = cropCoordinate(base, height, rows, y, flipT);
                quads.add(new Quad(normal, start.add(offset), end.add(offset), end.add(next), start.add(next),
                        swap ? sprite.getU(t0) : sprite.getU(s0), swap ? sprite.getU(t1) : sprite.getU(s1),
                        swap ? sprite.getV(s0) : sprite.getV(t0), swap ? sprite.getV(s1) : sprite.getV(t1), swap));
            }
        }
    }

    private static float cropCoordinate(double at, double size, int sections, int index, boolean flip) {
        double offset = sections == 1 ? (1 - size) * .5 : index * (1 - size);
        double value = at * size + offset;
        return (float)(flip ? 1 - value : value);
    }

    void render(CatenaryRenderer.Beams out) {
        out.begin(SURFACE);
        draw(out,faces,-1);
        for (var entry : copied.entrySet()) {
            out.begin(entry.getKey().layer());
            draw(out, entry.getValue(), entry.getKey().tint());
        }
        if (!jackets.isEmpty()) {
            out.begin(INSULATION);
            draw(out,jackets,0xff000000 | ClippedLeadEntity.JACKET);
        }
    }

    private static void draw(CatenaryRenderer.Beams out,List<Quad> group,int tint) {
        for (var face : group) {
            out.normal((float) face.normal.x, (float) face.normal.y, (float) face.normal.z);
            vertex(out, tint, face.a, face.left, face.top);
            vertex(out, tint, face.b, face.swap ? face.left : face.right, face.swap ? face.bottom : face.top);
            vertex(out, tint, face.c, face.right, face.bottom);
            vertex(out, tint, face.d, face.swap ? face.right : face.left, face.swap ? face.top : face.bottom);
        }
    }

    private static void vertex(CatenaryRenderer.Beams out, int tint, Vec3 p, float u, float v) {
        out.vertex((float) p.x, (float) p.y, (float) p.z, tint, u, v);
    }

    private record Quad(Vec3 normal, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float left, float right, float top, float bottom,
                        boolean swap) {}
}
