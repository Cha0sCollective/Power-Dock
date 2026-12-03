package org.cha0scollective.powerdock.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.cha0scollective.powerdock.CarriageWires;
import org.patryk3211.powergrid.electricity.wire.WireEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Pseudo
@Mixin(targets = "com.lycoris.loconautics.trainphysics.spawn.TrainStructures", remap = false)
abstract class StoredCarriageWires {
    @Inject(method = "wipePlot", at = @At("HEAD"), require = 0)
    private static void powerdock$removePackedWires(ServerLevel level, ServerSubLevel body, CallbackInfo ci) {
        CarriageWires.removePackedWires(level, body);
    }

    @WrapOperation(method = "place", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;placeInWorld(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructurePlaceSettings;Lnet/minecraft/util/RandomSource;I)Z"))
    private static boolean powerdock$placeInternalWires(StructureTemplate template, ServerLevelAccessor world,
            BlockPos origin, BlockPos pivot, StructurePlaceSettings settings, RandomSource random, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) CompoundTag structure,
            @Share("placedWires") LocalRef<List<WireEntity>> wires) {
        boolean placed = original.call(template, world, origin, pivot, settings, random, flags);
        // Restore to the placed blocks first. PG then carries the leads through normal carriage assembly.
        if (placed && settings.isIgnoreEntities() && world instanceof ServerLevel level)
            wires.set(CarriageWires.place(level, structure, template.getSize(), origin, settings));
        return placed;
    }

    @Inject(method = "place", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/lycoris/loconautics/trainphysics/spawn/TrainStructures$Placement;failed(Ljava/lang/String;)Lcom/lycoris/loconautics/trainphysics/spawn/TrainStructures$Placement;"))
    private static void powerdock$discardWiresOnFailure(CallbackInfoReturnable<?> ci,
            @Share("placedWires") LocalRef<List<WireEntity>> wires) {
        if (wires.get() != null) wires.get().forEach(WireEntity::discard);
    }
}
