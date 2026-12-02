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
 * Animated GIF read from [file], one GPU texture per frame. A white background touching the edges is made transparent
 * and the empty margin cropped away. The file is checked about once a second, so replacing or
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
                return cropToContent(out.onEach { clearBackground(it.first) })
            }
        } finally {
            reader.dispose()
        }
    }

    /** Makes near-white (or already clear) pixels connected to the image edge transparent; white inside the picture stays. */
    private fun clearBackground(image: BufferedImage) {
        val w = image.width
        val h = image.height
        val seen = BooleanArray(w * h)
        val stack = ArrayDeque<Int>()
        fun push(x: Int, y: Int) {
            val i = y * w + x
            if (seen[i]) return
            seen[i] = true
            val argb = image.getRGB(x, y)
            val a = argb ushr 24
            val r = argb shr 16 and 0xFF
            val gr = argb shr 8 and 0xFF
            val b = argb and 0xFF
            if (a < 16 || (r >= WHITE_MIN && gr >= WHITE_MIN && b >= WHITE_MIN)) stack.addLast(i)
        }
        for (x in 0 until w) { push(x, 0); push(x, h - 1) }
        for (y in 0 until h) { push(0, y); push(w - 1, y) }
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            val x = i % w
            val y = i / w
            image.setRGB(x, y, 0)
            if (x > 0) push(x - 1, y)
            if (x < w - 1) push(x + 1, y)
            if (y > 0) push(x, y - 1)
            if (y < h - 1) push(x, y + 1)
        }
    }

    /** Crops every frame to the box holding any visible pixel of any frame, and updates [width] / [height]. */
    private fun cropToContent(frames: List<Pair<BufferedImage, Int>>): List<Pair<BufferedImage, Int>> {
        var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE; var x1 = -1; var y1 = -1
        for ((image, _) in frames) for (y in 0 until image.height) for (x in 0 until image.width) {
            if (image.getRGB(x, y) ushr 24 < 16) continue
            if (x < x0) x0 = x
            if (y < y0) y0 = y
            if (x > x1) x1 = x
            if (y > y1) y1 = y
        }
        if (x1 < 0) return frames // nothing visible: keep as is
        width = x1 - x0 + 1
        height = y1 - y0 + 1
        return frames.map { (image, delay) -> image.getSubimage(x0, y0, width, height) to delay }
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
        const val WHITE_MIN = 230 // background removal: R, G and B all at least this
    }
}
