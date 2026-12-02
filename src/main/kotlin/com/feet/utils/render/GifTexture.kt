package com.feet.utils.render

import com.feet.FeetMod
import com.feet.FeetMod.mc
import com.mojang.blaze3d.platform.NativeImage
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.Identifier
import org.w3c.dom.Node
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.imageio.metadata.IIOMetadataNode

/**
 * Animated GIF read from [file], one GPU texture per frame. The file is checked about once a second, so replacing or
 * deleting it takes effect without a restart. Use only on the render thread.
 */
class GifTexture(private val file: File, private val name: String) {

    private class Frame(val id: Identifier, val delayMs: Int)

    private var frames = emptyList<Frame>()
    private var totalMs = 1
    private var loadedStamp = -1L // lastModified of the loaded file, 0 = no file
    private var lastCheck = 0L

    var width = 0
        private set
    var height = 0
        private set

    /** Frame to show at [timeMs] (looping), or null when there is no readable GIF. */
    fun frame(timeMs: Long): Identifier? {
        val now = System.currentTimeMillis()
        if (now - lastCheck > 1000) {
            lastCheck = now
            val stamp = if (file.isFile) file.lastModified() else 0L
            if (stamp != loadedStamp) {
                loadedStamp = stamp
                reload()
            }
        }
        if (frames.isEmpty()) return null
        var t = (timeMs % totalMs).toInt()
        for (f in frames) {
            if (t < f.delayMs) return f.id
            t -= f.delayMs
        }
        return frames.last().id
    }

    private fun reload() {
        frames.forEach { mc.textureManager.release(it.id) }
        frames = emptyList()
        if (!file.isFile) return
        try {
            val decoded = decode()
            frames = decoded.mapIndexed { i, (image, delay) ->
                val id = Identifier.fromNamespaceAndPath("feet", "gif/$name/$i")
                val native = NativeImage(image.width, image.height, false)
                for (y in 0 until image.height) for (x in 0 until image.width) native.setPixel(x, y, image.getRGB(x, y))
                mc.textureManager.register(id, DynamicTexture({ "feet gif $name $i" }, native))
                Frame(id, delay)
            }
            totalMs = frames.sumOf { it.delayMs }.coerceAtLeast(1)
        } catch (e: Exception) {
            FeetMod.logger.warn("Couldn't read GIF ${file.name}", e)
        }
    }

    /** Full frames (partial GIF frames drawn onto the previous ones) with their delays in ms. */
    private fun decode(): List<Pair<BufferedImage, Int>> {
        val reader = ImageIO.getImageReadersByFormatName("gif").next()
        try {
            ImageIO.createImageInputStream(file).use { input ->
                reader.input = input
                val count = reader.getNumImages(true).coerceAtMost(MAX_FRAMES)
                val screen = (reader.streamMetadata?.getAsTree("javax_imageio_gif_stream_1.0") as? IIOMetadataNode)
                    ?.let { child(it, "LogicalScreenDescriptor") }
                width = screen?.getAttribute("logicalScreenWidth")?.toIntOrNull()?.takeIf { it > 0 } ?: reader.getWidth(0)
                height = screen?.getAttribute("logicalScreenHeight")?.toIntOrNull()?.takeIf { it > 0 } ?: reader.getHeight(0)
                val canvas = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
                val g = canvas.createGraphics()
                val out = ArrayList<Pair<BufferedImage, Int>>()
                for (i in 0 until count) {
                    val image = reader.read(i)
                    val meta = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0") as IIOMetadataNode
                    val desc = child(meta, "ImageDescriptor")
                    val control = child(meta, "GraphicControlExtension")
                    val x = desc?.getAttribute("imageLeftPosition")?.toIntOrNull() ?: 0
                    val y = desc?.getAttribute("imageTopPosition")?.toIntOrNull() ?: 0
                    // GIF delays are in 1/100 s; 0-1 means "as fast as possible", which browsers show at 100 ms.
                    val delay = (control?.getAttribute("delayTime")?.toIntOrNull() ?: 10).let { if (it <= 1) 10 else it } * 10
                    g.drawImage(image, x, y, null)
                    out += BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { drawImage(canvas, 0, 0, null); dispose() } } to delay
                    if (control?.getAttribute("disposalMethod") == "restoreToBackgroundColor") {
                        g.composite = java.awt.AlphaComposite.Clear
                        g.fillRect(x, y, image.width, image.height)
                        g.composite = java.awt.AlphaComposite.SrcOver
                    }
                }
                g.dispose()
                return out
            }
        } finally {
            reader.dispose()
        }
    }

    private fun child(node: Node, name: String): IIOMetadataNode? {
        var c = node.firstChild
        while (c != null) {
            if (c.nodeName == name) return c as IIOMetadataNode
            c = c.nextSibling
        }
        return null
    }

    private companion object {
        const val MAX_FRAMES = 200
    }
}
