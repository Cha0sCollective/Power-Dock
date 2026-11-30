package org.cha0scollective.powerdock.gametest;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.cha0scollective.powerdock.HangerFixture;

@GameTestHolder("powerdock_single_wire")
@PrefixGameTestTemplate(false)
public final class SteadyArmGameTest {
    @GameTest(template = "empty")
    public static void contactAndClearance(GameTestHelper test) throws ReflectiveOperationException {
        // The shared gameplay/render layout is package-private in the production mod.
        var frameType = Class.forName("org.cha0scollective.powerdock.HangerFrame");
        var styleType = Class.forName("org.cha0scollective.powerdock.FrameStyle");
        var floating = styleType.getDeclaredField("FLOATING");
        floating.setAccessible(true);
        var change = styleType.getDeclaredMethod("change", int.class);
        change.setAccessible(true);
        var make = frameType.getDeclaredConstructor(HangerFixture.class, styleType, Vec3.class);
        make.setAccessible(true);
        var member = frameType.getDeclaredMethod("member", String.class);
        member.setAccessible(true);
        var point = member.getReturnType().getDeclaredMethod("point", double.class, double.class, double.class);
        point.setAccessible(true);
        var shapeOf = frameType.getDeclaredMethod("steadyHeadShape");
        shapeOf.setAccessible(true);
        var right = floating.get(null);
        var left = change.invoke(change.invoke(right, 8), 9);
        for (double angle : new double[]{0, Math.PI / 2, Math.PI / 4}) {
            var across = new Vec3(Math.cos(angle), 0, -Math.sin(angle));
            var depth = new Vec3(-across.z, 0, across.x);
            for (var style : new Object[]{left, right}) {
                for (int lift : new int[]{0, 3}) {
                    var base = new Vec3(angle == 0 ? .5 : .57, lift, angle == 0 ? .5 : .44);
                    var wire = new Vec3(.5, lift + 5.0 / 16, .5);
                    var fixture = new HangerFixture(wire, across.scale(.5), base, -7, 7, true);
                    var frame = make.newInstance(fixture, style, across);
                    var clip = member.invoke(frame, "contact-clamp");
                    var bottom = (Vec3) point.invoke(clip, 0., -1., .5);
                    test.assertTrue(bottom.distanceToSqr(wire) < 1e-12, "Clamp underside must meet the contact wire");
                    var pin = (Vec3) point.invoke(member.invoke(frame, "pivot-clevis"), 0., 0., 0.);
                    test.assertTrue(pin.subtract(wire).dot(across) * (style == left ? -1 : 1) > .8, "Pivot mounted on wrong side");
                    test.assertTrue(member.invoke(frame, "composite-core") != null && member.invoke(frame, "insulator") == null,
                            "Single head must insulate the arm outboard");
                    var shape = (VoxelShape) shapeOf.invoke(frame);
                    for (double x : new double[]{-3.5 / 16, 3.5 / 16}) {
                        var tip = base.add(across.scale(x)).add(depth.scale(4.5 / 16)).add(0, 11.0 / 16 - lift, 0);
                        test.assertTrue(shape.toAabbs().stream().anyMatch(box -> box.contains(tip)) == (x < 0),
                                "Only the live PG post should be selectable");
                    }
                    test.assertTrue(shape == shapeOf.invoke(frame), "Head pick shape must be cached");
                    if (angle == 0 && lift == 0) test.assertTrue(shape.toAabbs().stream()
                                    .noneMatch(box -> box.intersects(new AABB(.2, .33, .2, .35, .49, .35))),
                            "Removed feeder enclosure must leave an open corner");
                }
            }
        }
        var dual = make.newInstance(new HangerFixture(new Vec3(.5, 5.0 / 16, .5), new Vec3(.5, 0, 0),
                new Vec3(.5, 0, .5), -7, 7), right, new Vec3(1, 0, 0));
        test.assertTrue(member.invoke(dual, "insulator") != null && member.invoke(dual, "registration-arm") == null,
                "Double-wire hanger must retain its upright insulators");
        test.succeed();
    }
}
