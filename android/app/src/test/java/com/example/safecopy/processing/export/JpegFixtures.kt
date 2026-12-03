package com.example.safecopy.processing.export

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** Настоящий JPEG: цветной градиент с красной рамкой. */
internal fun sampleJpeg(width: Int, height: Int): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    for (y in 0 until height) for (x in 0 until width) {
        image.setRGB(x, y, Color(x * 255 / width, y * 255 / height, 128).rgb)
    }
    image.createGraphics().apply {
        color = Color.RED
        fillRect(0, 0, width, 10)
        dispose()
    }
    return ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
}

internal fun segment(type: Int, payload: ByteArray): ByteArray {
    val length = payload.size + 2
    return byteArrayOf(0xFF.toByte(), type.toByte(), (length shr 8).toByte(), length.toByte()) + payload
}
