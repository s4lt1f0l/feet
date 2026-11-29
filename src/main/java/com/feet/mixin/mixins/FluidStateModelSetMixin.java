// Adapted from SkyHanni (https://github.com/hannibal002/SkyHanni), LGPL-2.1. See licenses/NOTICE.txt.
package com.feet.mixin.mixins;

import com.feet.features.impl.render.LavaModels;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidStateModelSet;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(FluidStateModelSet.class)
public abstract class FluidStateModelSetMixin {

    @Inject(method = "bake", at = @At("RETURN"))
    private static void feet$onBake(CallbackInfoReturnable<Map<Fluid, FluidModel>> cir) {
        LavaModels.onModelsBaked(cir.getReturnValue());
    }

    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private FluidModel feet$replaceLava(FluidModel original, FluidState state) {
        return LavaModels.getReplacementModel(state, original);
    }
}
