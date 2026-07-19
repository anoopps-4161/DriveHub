package com.anoop.drivehub

import android.graphics.Bitmap

object FastBlur {

    fun blur(sentBitmap: Bitmap, radius: Int): Bitmap {

        val bitmap = sentBitmap.copy(
            sentBitmap.config ?: Bitmap.Config.ARGB_8888,
            true
        )

        if (radius < 1) {
            return bitmap
        }

        val w = bitmap.width
        val h = bitmap.height

        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)

        var yi = 0

        for (y in 0 until h) {

            for (x in 0 until w) {

                var r = 0
                var g = 0
                var b = 0
                var count = 0

                for (ry in -radius..radius) {

                    val iy = y + ry

                    if (iy in 0 until h) {

                        for (rx in -radius..radius) {

                            val ix = x + rx

                            if (ix in 0 until w) {

                                val color = pix[iy * w + ix]

                                r += color shr 16 and 0xff
                                g += color shr 8 and 0xff
                                b += color and 0xff

                                count++
                            }
                        }
                    }
                }

                pix[yi] =
                    (-0x1000000
                            or ((r / count) shl 16)
                            or ((g / count) shl 8)
                            or (b / count))

                yi++
            }
        }

        bitmap.setPixels(pix, 0, w, 0, 0, w, h)

        return bitmap
    }
}