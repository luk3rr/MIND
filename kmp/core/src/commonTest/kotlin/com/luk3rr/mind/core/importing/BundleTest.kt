/*
 * Filename: BundleTest.kt
 * Created on: December 2, 2026
 * Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
 */

package com.luk3rr.mind.core.importing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class FakeZip(private val members: Map<String, ByteArray>) : ZipArchive {
    var closed = false

    override val files = members.map { ZipFileInfo(it.key, it.value.size.toLong()) }

    override fun read(name: String, limit: Long) = members[name]?.takeIf { it.size <= limit }

    override fun close() {
        closed = true
    }
}

private fun formats(zip: ZipArchive?) = object : ImportFormats {
    override fun openZip(bytes: ByteArray) = zip

    override fun readXlsx(bytes: ByteArray): List<List<String>> = emptyList()

    override fun writeXlsx(sheets: List<SheetToWrite>) = ByteArray(0)
}

private val SHEET = "subtipo,frente,verso\nqa,A,B\n".encodeToByteArray()

class BundleTest {
    private fun open(vararg members: Pair<String, ByteArray>) =
        openBundle(ByteArray(0), formats(FakeZip(members.toMap())))

    @Test
    fun theSheetAndThePicturesAreSeparatedAndNoiseIsIgnored() {
        val bundle = open(
            "dados/cartoes.csv" to SHEET,
            "imagens/Foto.PNG" to byteArrayOf(1),
            "imagens/b/Foto.png" to byteArrayOf(2),
            "__MACOSX/dados/._cartoes.csv" to byteArrayOf(3),
            "imagens/.oculto" to byteArrayOf(4),
        )
        assertEquals("csv", bundle.format)
        assertEquals(listOf(2), bundle.table.rows.map { it.line })
        assertEquals(2, bundle.find("foto.png").size)
        assertEquals(listOf("imagens/Foto.PNG"), bundle.find("imagens/Foto.PNG"))
        assertEquals(emptyList(), bundle.find("oculto"))
        assertEquals(1, bundle.read("imagens/Foto.PNG").size)
        assertFailsWith<ImportFailure> { bundle.read("nao-existe.png") }
        bundle.close()
    }

    @Test
    fun anArchiveWithoutOneSheetOrWithUnsafePathsIsRefused() {
        fun message(block: () -> Unit) = assertFailsWith<ImportFailure>(block = block).message
        assertEquals("O arquivo não é um .zip válido.", message { openBundle(ByteArray(0), formats(null)) })
        assertEquals("O .zip não tem uma planilha (.csv ou .xlsx).", message { open("a.png" to byteArrayOf(1)) })
        assertEquals(
            "O .zip tem mais de uma planilha. Deixe só uma.",
            message {
                open("a.csv" to SHEET, "b.csv" to SHEET)
            },
        )
        assertEquals("O arquivo não é um .zip válido.", message { open("../fora.csv" to SHEET) })
        assertEquals("O arquivo não é um .zip válido.", message { open("C:/x.csv" to SHEET) })
        assertTrue(message { open("a.csv" to ByteArray(MAX_IMPORT_BYTES.toInt() + 1)) }!!.contains("10 MB"))
    }
}
