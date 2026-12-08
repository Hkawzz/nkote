package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.OutputStream
import java.time.LocalDate

/** v0.10 (etapa B do PC, ADR 0040): a cópia para o PC. Valores fictícios. */
class CopiaParaPcTest {
    @get:Rule val tmp = TemporaryFolder()
    private val banco = AberturaDeBackup.bancoEmMemoria()
    private val relogio = object : Relogio {
        private var t = 1_796_126_400_000L
        private var n = 0
        override fun agora(): Long = t.also { t += 1_000 }
        override fun hoje(): LocalDate = LocalDate.of(2026, 12, 1)
        override fun novoId(): String = "pc-${n++}"
    }
    private val registro = RegistroDaCopiaEmMemoria()
    private lateinit var servico: CopiaParaPcServico

    private class PastaNoDisco(val dir: File) : PastaDeBackup {
        override fun listar() = dir.listFiles().orEmpty().map { ArquivoDeBackup(it.name, it.name) }
        override fun criar(nome: String): OutputStream = File(dir, nome).outputStream()
        override fun apagar(arquivo: ArquivoDeBackup) { File(dir, arquivo.id).delete() }
    }

    private class PastaQuebrada : PastaDeBackup {
        override fun listar() = emptyList<ArquivoDeBackup>()
        override fun criar(nome: String): OutputStream = error("sem espaço")
        override fun apagar(arquivo: ArquivoDeBackup) = Unit
    }

    @After fun fechar() = banco.close()

    private fun mudarAlgo(nome: String) = runBlocking {
        ContaRepositorio(banco, Auditor(banco.auditoriaDao(), relogio), relogio).criar(Conta("", nome, Natureza.PROPRIO, null, 1_000, LocalDate.of(2026, 11, 1)))
    }

    @Test
    fun `so copia quando houve alteracao, mantem 3 e nunca apaga outro arquivo`() = runBlocking {
        servico = CopiaParaPcServico(banco, relogio, BackupServico(banco, relogio, "teste", tmp.newFolder("copias"), RegistroDeBackupEmMemoria()), registro)
        val dir = tmp.newFolder("NKote-PC")
        File(dir, "nkote-auto-2026-11-30-090000.nkote").writeText("outro")
        File(dir, "anotacoes.txt").writeText("outro")
        val pasta = PastaNoDisco(dir)
        assertEquals(ResultadoCopiaParaPc.DESLIGADA, servico.executar(pasta))
        registro.ligada = true
        mudarAlgo("Pix")
        assertEquals(ResultadoCopiaParaPc.COPIADA, servico.executar(pasta))
        assertEquals(ResultadoCopiaParaPc.SEM_ALTERACAO, servico.executar(pasta)) // nada mudou
        for (i in 1..4) { mudarAlgo("Conta $i"); assertEquals(ResultadoCopiaParaPc.COPIADA, servico.executar(pasta)) }
        val nomes = dir.list()!!.toList()
        assertEquals(3, nomes.count { it.startsWith(CopiaParaPcServico.PREFIXO) })
        assertTrue("nkote-auto-2026-11-30-090000.nkote" in nomes)
        assertTrue("anotacoes.txt" in nomes)
        // A cópia é um backup válido e abre no PC, com a última alteração.
        val maisNova = nomes.filter { it.startsWith(CopiaParaPcServico.PREFIXO) }.max()
        val aberto = AberturaDeBackup.abrir(File(dir, maisNova), tmp.newFolder("trabalho"))
        assertEquals(5, aberto.carregarVisoes(relogio).financeira.contas.size)
        aberto.close()
        assertEquals(true, registro.ultimoOk)
        // "Fazer agora" copia mesmo sem alteração.
        assertEquals(ResultadoCopiaParaPc.COPIADA, servico.executar(pasta, forcar = true))
    }

    @Test
    fun `falha fica registrada sem quebrar nada`() = runBlocking {
        servico = CopiaParaPcServico(banco, relogio, BackupServico(banco, relogio, "teste", tmp.newFolder("copias"), RegistroDeBackupEmMemoria()), registro)
        registro.ligada = true
        mudarAlgo("Pix")
        assertEquals(ResultadoCopiaParaPc.FALHOU, servico.executar(null))
        assertTrue(registro.ultimaMensagem!!.contains("Escolha a pasta"))
        assertEquals(ResultadoCopiaParaPc.FALHOU, servico.executar(PastaQuebrada()))
        assertFalse(registro.ultimoOk!!)
        assertTrue(registro.ultimaMensagem!!.contains("sem espaço"))
        // A marca não andou: na próxima vez com a pasta boa, copia.
        assertEquals(ResultadoCopiaParaPc.COPIADA, servico.executar(PastaNoDisco(tmp.newFolder("ok"))))
    }
}
