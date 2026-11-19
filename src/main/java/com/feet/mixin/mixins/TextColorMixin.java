package com.feet.mixin.mixins;

import com.feet.features.impl.skyblock.Clock;
import com.feet.utils.ChromaTextColor;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.network.chat.TextColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TextColor.class)
public class TextColorMixin implements ChromaTextColor {

    @Unique
    private int feet$chromaIndex = -1;

    @Override
    public void feet$setChromaIndex(int index) {
        this.feet$chromaIndex = index;
    }

    // Only marker instances created by Clock have an index; every other color is untouched.
    @ModifyReturnValue(method = "getValue", at = @At("RETURN"))
    private int chromaValue(int original) {
        return feet$chromaIndex >= 0 ? Clock.chromaColor(feet$chromaIndex) : original;
    }
}
