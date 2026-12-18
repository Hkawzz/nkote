package com.hkawzz.nkote.dados

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.OutputStream

/** v0.13 (item 6, ADR 0051): a ficha de cada backup automático e a conferência. Dados fictícios. */
class ConferenciaDeBackupTest {
    @get:Rule val tmp = TemporaryFolder()
    private val relogio = RelogioDaSincronizacao(RelogioDeTeste(prefixo = "conf"))
    private lateinit var banco: NkPayBanco
    private lateinit var s: ServicosDoNucleo
    private lateinit var dir: File
    private lateinit var pasta: PastaNoDisco
    private lateinit var auto: BackupAutomaticoServico

    class PastaNoDisco(val dir: File) : PastaDeBackup {
        override fun listar() = dir.listFiles().orEmpty().filter { it.isFile }.map { ArquivoDeBackup(it.name, it.path) }
        override fun criar(nome: String): OutputStream = File(dir, nome).outputStream()
        override fun apagar(arquivo: ArquivoDeBackup) { File(arquivo.id).delete() }
        override fun ler(arquivo: ArquivoDeBackup): ByteArray = File(arquivo.id).readBytes()
    }

    private fun conferencia() = ConferenciaDeBackup(relogio, { AberturaDeBackup.bancoEmMemoria() }, tmp.newFolder())

    @Before fun montar(): Unit = runBlocking {
        banco = AberturaDeBackup.bancoEmMemoria()
        s = ServicosDoNucleo(banco, relogio)
        CenarioFicticio.montar(s)
        dir = tmp.newFolder("backup")
        pasta = PastaNoDisco(dir)
        auto = BackupAutomaticoServico(banco, relogio, BackupServico(banco, relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria()))
    }

    @After fun fechar() = banco.close()

    @Test fun `cada backup automatico leva a ficha com os numeros do app`(): Unit = runBlocking {
        assertTrue(auto.executar(pasta))
        val nkote = dir.listFiles()!!.single { it.name.endsWith(BackupServico.EXTENSAO) }
        val json = File(dir, FichaDoBackup.nomeDaFicha(nkote.name))
        assertTrue(json.exists())
        val ficha = FichaDoBackup.json.decodeFromString(FichaDoBackup.serializer(), json.readText())
        val v = banco.carregarVisoes(relogio)
        assertEquals(v.financeira.resumo.dinheiroProprio, ficha.saldoTotal)
        assertEquals(v.financeira.resumo.disponivel, ficha.disponivel)
        assertEquals(v.financeira.movimentacoes.size, ficha.movimentacoes)
        assertTrue("o cenário tem cartão e crediário", ficha.cartoes.size >= 2)
        assertTrue(ficha.cartoes.any { it.valor > 0 })
        assertFalse(ficha.contas.any { c -> ficha.cartoes.any { it.id == c.id } })
    }

    @Test fun `conferir o backup mais novo da ficha certa`(): Unit = runBlocking {
        auto.executar(pasta)
        val r = conferencia().conferirOMaisNovo(pasta)
        assertEquals(r.detalhes.toString(), ResultadoDaConferencia.Situacao.CONFERIDO, r.situacao)
        assertTrue(r.texto, r.texto.matches(Regex("Backup de \\d{2}/\\d{2} conferido ✓")))
        assertFalse(r.problema)
    }

    @Test fun `sem ficha a conferencia e parcial`(): Unit = runBlocking {
        auto.executar(pasta)
        dir.listFiles()!!.filter { it.name.endsWith(".json") }.forEach { it.delete() }
        val r = conferencia().conferirOMaisNovo(pasta)
        assertEquals(ResultadoDaConferencia.Situacao.PARCIAL, r.situacao)
        assertTrue(r.texto, r.texto.contains("conferido parcialmente"))
    }

    @Test fun `ficha que nao bate aparece em vermelho com a diferenca`(): Unit = runBlocking {
        auto.executar(pasta)
        val json = dir.listFiles()!!.single { it.name.endsWith(".json") }
        val ficha = FichaDoBackup.json.decodeFromString(FichaDoBackup.serializer(), json.readText())
        val mexida = ficha.copy(saldoTotal = ficha.saldoTotal + 100, contas = ficha.contas + LinhaDaFicha("sumiu", "Conta sumida", 1_000))
        json.writeText(FichaDoBackup.json.encodeToString(FichaDoBackup.serializer(), mexida))
        val r = conferencia().conferirOMaisNovo(pasta)
        assertEquals(ResultadoDaConferencia.Situacao.DIVERGENTE, r.situacao)
        assertTrue(r.problema)
        assertTrue(r.detalhes.toString(), r.detalhes.any { it.startsWith("Saldo total:") })
        assertTrue(r.detalhes.toString(), r.detalhes.any { it == "Conta “Conta sumida” não está no backup" })
    }

    @Test fun `backup estragado nao abre`(): Unit = runBlocking {
        auto.executar(pasta)
        val nkote = dir.listFiles()!!.single { it.name.endsWith(BackupServico.EXTENSAO) }
        nkote.writeBytes(nkote.readBytes().copyOf(200))
        val r = conferencia().conferirOMaisNovo(pasta)
        assertEquals(ResultadoDaConferencia.Situacao.NAO_ABRE, r.situacao)
        assertTrue(r.problema)
    }

    @Test fun `pasta sem backup e a conferencia semanal`(): Unit = runBlocking {
        assertEquals(ResultadoDaConferencia.Situacao.SEM_BACKUP, conferencia().conferirOMaisNovo(pasta).situacao)
        assertTrue(ConferenciaDeBackup.precisaConferir(null, 0))
        assertFalse(ConferenciaDeBackup.precisaConferir(1_000, 1_000 + ConferenciaDeBackup.SEMANA_MS - 1))
        assertTrue(ConferenciaDeBackup.precisaConferir(1_000, 1_000 + ConferenciaDeBackup.SEMANA_MS))
    }

    @Test fun `os 7 mais novos ficam e a ficha de um apagado vai junto`(): Unit = runBlocking {
        File(dir, "nkote-manual.nkote").writeText("manual")
        // Nomes com segundos diferentes: o relógio de teste anda 1 s a cada leitura.
        repeat(9) { auto.executar(pasta) }
        val nkotes = dir.listFiles()!!.filter { it.name.startsWith(BackupAutomaticoServico.PREFIXO) && it.name.endsWith(BackupServico.EXTENSAO) }
        val fichas = dir.listFiles()!!.filter { it.name.endsWith(".json") }
        assertEquals(BackupAutomaticoServico.MANTER, nkotes.size)
        assertEquals(nkotes.map { FichaDoBackup.nomeDaFicha(it.name) }.toSet(), fichas.map { it.name }.toSet())
        assertTrue(File(dir, "nkote-manual.nkote").exists())
    }

    @Test fun `data pelo nome do arquivo`() {
        assertNotNull(ConferenciaDeBackup.dataPeloNome("nkote-auto-2026-12-16-030000.nkote"))
        assertEquals(null, ConferenciaDeBackup.dataPeloNome("meu-backup.nkote"))
    }
}
