package com.feet.mixin.mixins;

import com.feet.features.impl.skyblock.DyePreview;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dye Preview: swaps the dye on your own worn armor (client render only). */
@Mixin(HumanoidMobRenderer.class)
public abstract class HumanoidMobRendererMixin {

    @Inject(method = "getEquipmentIfRenderable", at = @At("RETURN"), cancellable = true)
    private static void feet$dyePreview(LivingEntity entity, EquipmentSlot slot, CallbackInfoReturnable<ItemStack> cir) {
        cir.setReturnValue(DyePreview.armor(entity, slot, cir.getReturnValue()));
    }
}
