package com.hkawzz.nkote.dados

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * v0.11 (pré-requisito da fase 2): o banco próprio do PC, num arquivo, nasce só da importação de
 * um `.nkote` (a base do celular), dá os mesmos números, continua lá ao reabrir e nunca é
 * substituído por outra importação. O arquivo de origem não é alterado. Valores fictícios.
 */
class BancoDoPcTest {
    @get:Rule val tmp = TemporaryFolder()

    private suspend fun baseFicticia(): Pair<File, Map<String, String>> {
        val relogio = RelogioDeTeste()
        val celular = AberturaDeBackup.bancoEmMemoria()
        try {
            CenarioFicticio.montar(ServicosDoNucleo(celular, relogio))
            val arquivo = File(tmp.root, "nkote-base.nkote")
            arquivo.outputStream().use { BackupServico(celular, relogio, "teste", tmp.newFolder("copias-celular"), RegistroDeBackupEmMemoria()).exportar(it) }
            return arquivo to Paridade.numeros(celular.carregarVisoes(relogio), relogio.hoje())
        } finally {
            celular.close()
        }
    }

    @Test
    fun `importa a base para um arquivo e reabre com os mesmos numeros`() = runBlocking {
        val (base, esperado) = baseFicticia()
        val antes = base.readBytes()
        val destino = File(tmp.root, "NKote/banco/nkote.db")
        val relogio = RelogioDeTeste()
        AberturaDeBackup.importarParaArquivo(base, destino, tmp.newFolder("trabalho"), relogio).close()
        assertTrue(destino.exists())
        assertFalse(File(destino.path + ".importando").exists())
        assertArrayEquals("a base nunca é alterada", antes, base.readBytes())

        val reaberto = AberturaDeBackup.bancoNoArquivo(destino)
        try {
            assertEquals(esperado, Paridade.numeros(reaberto.carregarVisoes(relogio), relogio.hoje()))
        } finally {
            reaberto.close()
        }
    }

    @Test
    fun `nao substitui um banco que ja existe`() = runBlocking {
        val (base, _) = baseFicticia()
        val destino = File(tmp.root, "nkote.db")
        AberturaDeBackup.importarParaArquivo(base, destino, tmp.newFolder("t1")).close()
        val tamanho = destino.length()
        val erro = runCatching { AberturaDeBackup.importarParaArquivo(base, destino, tmp.newFolder("t2")) }.exceptionOrNull()
        assertTrue(erro is AberturaDeBackup.Recusado)
        assertEquals(tamanho, destino.length())
    }

    @Test
    fun `arquivo corrompido nao deixa banco pela metade`() = runBlocking {
        val ruim = File(tmp.root, "ruim.nkote").apply { writeBytes(ByteArray(300) { it.toByte() }) }
        val destino = File(tmp.root, "nkote.db")
        assertTrue(runCatching { AberturaDeBackup.importarParaArquivo(ruim, destino, tmp.newFolder("t")) }.isFailure)
        assertFalse(destino.exists())
        assertFalse(File(destino.path + ".importando").exists())
    }
}
