package com.juanjoprogram.cromapaint.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que llega del asistente. */
class AnswerTest {
    @Test
    fun ordenaTitulosListasYParrafos() {
        val blocks = readPassages("Una frase.\n\n### Cómo **se** mezcla\n- **Base:** amarillo\n- Azul\n1. Uno\n2) Dos\n###\n**Truco:** poco a poco")
        assertEquals(
            listOf(
                Passage.Paragraph("Una frase."), Passage.Title("Cómo se mezcla"),
                Passage.Items(false, listOf("**Base:** amarillo", "Azul")), Passage.Items(true, listOf("Uno", "Dos")),
                Passage.Paragraph("**Truco:** poco a poco"),
            ),
            blocks,
        )
        assertTrue(readPassages("").isEmpty())
    }

    @Test
    fun encuentraLosColores() {
        val words = ColorWords(listOf("Rojo" to "#ff0000", "Rojo violeta" to "#aa0055", "Azul" to "#0000ff"))
        assertEquals(listOf(3 to "#aa0055", 18 to "#0000ff"), words.find("El rojo violeta y AZUL"))
        assertTrue(words.find("enrojo, azulado").isEmpty())
        assertEquals("El árbol añil".length, plain("El árbol añil").length)
    }

    @Test
    fun leeEventosYDescartaLoRaro() {
        assertEquals("hola", (readEvent("""{"text":"hola"}""") as AskEvent.Text).text)
        assertEquals(AskEvent.End, readEvent("""{"end":true}"""))
        val mix = (readEvent("""{"mix":{"title":null,"name":"verde","hex":"#00ff00","items":[["azul",1],["amarillo",2]]}}""") as AskEvent.Mixed).mix
        assertNull(mix.title)
        assertEquals(listOf("azul" to 1, "amarillo" to 2), mix.items)
        for (bad in listOf("", "nada", "{}", """{"mix":{"name":"x"}}""", """{"mix":{"name":"x","hex":"rojo","items":[]}}""")) assertNull(bad, readEvent(bad))
    }
}
