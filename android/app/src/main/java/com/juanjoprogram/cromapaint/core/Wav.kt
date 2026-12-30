// La grabación de voz como archivo WAV. Sin nada de Android.
package com.juanjoprogram.cromapaint.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** PCM de 16 bits, mono, con su cabecera RIFF de 44 bytes. */
fun wavOf(pcm: ByteArray, rate: Int = 16_000): ByteArray =
    ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVE".toByteArray())
        // Formato PCM, un canal, 2 bytes por muestra.
        put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        put("data".toByteArray()).putInt(pcm.size).put(pcm)
    }.array()
