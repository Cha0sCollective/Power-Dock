package org.cha0scollective.powerdock.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.cha0scollective.powerdock.CarriageWires;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.UUID;

@Pseudo
@Mixin(targets = "com.lycoris.loconautics.trainphysics.spawn.SableTrainSpawner", remap = false)
abstract class RelocatedCarriageWires {
    @Inject(method = "place", at = @At("HEAD"), require = 0)
    private static void powerdock$rememberAnchors(CallbackInfoReturnable<Boolean> ci,
            @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) ServerSubLevel body,
            @Local(argsOnly = true) boolean teleport, @Share("anchors") LocalRef<Map<UUID, Vec3>> anchors) {
        if (teleport) anchors.set(CarriageWires.surfaceAnchors(level, body));
    }

    @Inject(method = "place", at = @At("RETURN"), require = 0)
    private static void powerdock$restoreAnchors(CallbackInfoReturnable<Boolean> ci,
            @Local(argsOnly = true) ServerLevel level, @Local(argsOnly = true) ServerSubLevel body,
            @Share("anchors") LocalRef<Map<UUID, Vec3>> anchors) {
        // A failed teleport can also put the body back on its original track.
        if (anchors.get() != null && !anchors.get().isEmpty())
            CarriageWires.restoreAnchors(level, body.getUniqueId(), anchors.get());
    }
}
