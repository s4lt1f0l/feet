package com.feet.utils.render

/**
 * Implemented on [net.minecraft.network.chat.TextColor] by TextColorMixin.
 * A TextColor with a chroma index >= 0 returns a live rainbow color from getValue().
 */
@Suppress("FunctionName")
interface ChromaTextColor {
    fun `feet$setChromaIndex`(index: Int)
}
