package org.cha0scollective.powerdock;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.wire.registry.WireRegistry;

final class SlipRingPonder {
    private static final BlockPos BODY = new BlockPos(4, 3, 4);
    private static final BlockPos SUPPLY = new BlockPos(2, 3, 4);
    // The plate and housing share one visible cell. The rotor has its own Ponder section.
    private static final int SECTION_HEIGHT = 4;
    private static final BlockPos PLATE = BODY.above(SECTION_HEIGHT);
    private static final BlockPos LOAD = PLATE.east(2).above();

    private SlipRingPonder() {}

    static void wiring(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        PonderPresentation.open(scene, "slip_ring", "Wiring a Swivel Bearing", 9, 1.3f);
        scene.setSceneOffsetY(-.8f);
        scene.rotateCameraY(-120);
        scene.world().showSection(util.select().fromTo(1, 1, 2, 4, 3, 5), Direction.DOWN);
        var rotor = scene.world().showIndependentSectionImmediately(util.select().fromTo(PLATE, LOAD));
        scene.world().moveSection(rotor, new Vec3(0, -SECTION_HEIGHT, 0), 0);
        scene.world().configureCenterOfRotation(rotor, PLATE.getCenter());
        scene.idle(14);

        var fitted = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("simulated:swivel_bearing")).defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.EAST).setValue(SwivelSlipRing.INSTALLED, true);
        var kit = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powerdock:slip_ring")));
        scene.overlay().showControls(BODY.getCenter(), Pointing.DOWN, 35).rightClick().withItem(kit);
        caption(scene, BODY.getCenter(), "Right-click the Swivel Bearing with the kit. A pair of copper posts appears on each rim.", 82);
        scene.idle(15);
        scene.world().setBlock(BODY, fitted, false);
        scene.idle(75);

        var wire = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire")));
        caption(scene, post(BODY, fitted, 0), "With Insulated Copper Wire, connect the shaft-side pair to your supply. Match Positive to Positive and Negative to Negative.", 102);
        wirePair(scene, fitted, SUPPLY, null, wire);
        caption(scene, post(BODY, fitted, 2), "Glue the resistor to the part that will turn and wire it to the other pair. You can wire all four posts before assembly.", 104);
        wirePair(scene, fitted, LOAD, rotor, wire);

        var assembled = (BooleanProperty)fitted.getBlock().getStateDefinition().getProperty("assembled");
        var plate = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("simulated:swivel_bearing_link_block"))
                .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST).setValue(SwivelSlipRing.INSTALLED, true);
        PonderPresentation.explain(scene, BODY.below().getCenter(), "Drive the bearing's cog to assemble it. The supply wires stay still and the resistor stays powered as it turns.", 98);
        scene.world().setBlock(BODY, fitted.setValue(assembled, true), false);
        scene.world().setBlock(PLATE, plate, false);
        scene.world().setKineticSpeed(util.select().position(BODY.below()), 16);
        scene.world().rotateSection(rotor, 360, 0, 0, 112);
        scene.idle(128);

        scene.world().setKineticSpeed(util.select().position(BODY.below()), 0);
        scene.world().setBlock(PLATE, Blocks.AIR.defaultBlockState(), false);
        scene.world().setBlock(BODY, fitted, false);
        PonderPresentation.explain(scene, post(BODY, fitted, 2), "Disassemble the bearing and both pairs return to the housing with their wires attached.", 90);
        scene.markAsFinished();
    }

    private static void caption(SceneBuilder scene, Vec3 point, String text, int ticks) {
        scene.overlay().showText(ticks).text(text).pointAt(point).placeNearTarget().attachKeyFrame();
    }

    private static Vec3 post(BlockPos pos, BlockState state, int index) {
        return Vec3.atLowerCornerOf(pos).add(SwivelSlipRing.post(state, index, true).getOrigin());
    }

    private static void wirePair(SceneBuilder scene, BlockState fitted, BlockPos device,
                                 ElementLink<WorldSectionElement> rotor, ItemStack wire) {
        for (int pin = 0; pin < 2; pin++) {
            int index = (rotor == null ? 0 : 2) + pin;
            var visiblePost = post(BODY, fitted, index);
            var rimPost = post(rotor == null ? BODY : PLATE, fitted, index);
            scene.overlay().showLine(pin == 0 ? PonderPalette.RED : PonderPalette.BLUE,
                    visiblePost, visiblePost.add(0, .36, 0), 34);
            scene.overlay().showControls(visiblePost, Pointing.DOWN, 22).rightClick().withItem(wire);
            scene.idle(14);
            int terminal = pin;
            scene.debug().enqueueCallback(active -> {
                var state = active.getWorld().getBlockState(device);
                var end = Vec3.atLowerCornerOf(device).add(((IElectric)state.getBlock()).terminal(state, terminal).getOrigin());
                var type = WireRegistry.forItem(wire.getItem());
                var dye = terminal == 0 ? DyeColor.GRAY : DyeColor.BLACK;
                if (type != null) PonderPresentation.addLead(active, rotor, rimPost, end, type, 0xff000000 | dye.getTextureDiffuseColor());
            });
            scene.idle(20);
        }
        scene.idle(41);
    }
}
