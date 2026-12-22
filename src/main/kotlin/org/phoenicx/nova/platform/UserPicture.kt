package org.phoenicx.nova.platform

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File

/** Gets a photo from this PC ready as a profile picture: a square from the middle, 512 px, PNG */
object UserPicture {
    fun prepare(f: File): ByteArray {
        val img = runCatching { Image.makeFromEncoded(f.readBytes()) }.getOrNull()
            ?: throw Exception("This file isn't a picture PHOENIXA can read. Use a JPG, PNG or WebP.")
        val side = minOf(img.width, img.height).toFloat()
        val left = (img.width - side) / 2f
        // Tall photos: a little above the middle, where the face usually is
        val top = (img.height - side) / 3f
        val out = minOf(512, side.toInt()).coerceAtLeast(1)
        val s = Surface.makeRasterN32Premul(out, out)
        s.canvas.drawImageRect(
            img, Rect.makeXYWH(left, top, side, side), Rect.makeWH(out.toFloat(), out.toFloat()),
            FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true,
        )
        return s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)?.bytes ?: throw Exception("Couldn't prepare the picture.")
    }
}
