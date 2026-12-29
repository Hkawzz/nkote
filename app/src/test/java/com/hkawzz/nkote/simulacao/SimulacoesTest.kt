package com.hkawzz.nkote.simulacao

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.FecharNoFim
import com.hkawzz.nkote.dados.ArquivoDeBackup
import com.hkawzz.nkote.dados.FichaDaSimulacao
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.PastaDeBackup
import com.hkawzz.nkote.dados.RelogioDaSincronizacao
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.TipoMovimentacao
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.LocalSimulacoes
import com.hkawzz.nkote.ui.LocalSimulando
import com.hkawzz.nkote.ui.NkPayApp
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.time.LocalDate

/** v0.13 (item 5, ADR 0050): o modo simulação no celular. Valores e nomes fictícios. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SimulacoesTest {
    // v1.0.0 (item 10): a pasta temporária some por último; antes, os bancos fecham depois de a tela sair.
    @get:Rule(order = 0) val tmp = TemporaryFolder()
    @get:Rule(order = 1) val fim = FecharNoFim()
    @get:Rule(order = 2) val regra = createComposeRule()

    class BackupNaMemoria : PastaDeBackup {
        val arquivos = mutableMapOf<String, ByteArrayOutputStream>()
        override fun listar() = arquivos.keys.map { ArquivoDeBackup(it, it) }
        override fun criar(nome: String): OutputStream = ByteArrayOutputStream().also { arquivos[nome] = it }
        override fun apagar(arquivo: ArquivoDeBackup) { arquivos.remove(arquivo.id) }
    }

    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var real: AppContainer
    private lateinit var arquivo: File
    private val backup = BackupNaMemoria()
    private val abertos = mutableListOf<NkPayBanco>()
    private lateinit var pix: String

    private fun <T> ok(r: Resultado<T>): T = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }
    private suspend fun despesa(c: AppContainer, valor: Long, descricao: String) =
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 12, 10), valor, pix, null, null, descricao)))

    private val criadas = mutableListOf<Simulacoes>()

    private fun simulacoes() = Simulacoes(
        contexto, real,
        abrirBanco = { Room.databaseBuilder(contexto, NkPayBanco::class.java, arquivo.path).build().also { abertos += it } },
        arquivoDoBanco = { arquivo },
        pastaDoBackup = { backup },
    ).also { criadas += it }

    @Before fun montar(): Unit = runBlocking {
        arquivo = File(tmp.newFolder("bancos"), "simulacao.db")
        File(contexto.filesDir, "simulacao").deleteRecursively()
        File(contexto.filesDir, "simulacoes").deleteRecursively()
        real = fim.container(AppContainer(Room.inMemoryDatabaseBuilder(contexto, NkPayBanco::class.java).build(), RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder()))
        real.categorias.garantirCategoriasIniciais()
        pix = ok(real.contas.criar(Conta("", "Pix ficticio", Natureza.PROPRIO, null, 50_000, LocalDate.of(2026, 12, 1))))
        despesa(real, 1_200, "Mercado")
        // Depois de a tela sair (e antes do app de verdade): o container da simulação que ficou
        // aberta para as consultas antes de o banco dela fechar.
        fim.depois {
            criadas.forEach { s -> s.atual.value?.let { runCatching { it.fechar() } } }
            abertos.forEach { runCatching { it.close() } }
        }
    }

    @Test fun `comecar dos numeros de agora e salvar leva so as mudancas`(): Unit = runBlocking {
        val s = simulacoes()
        s.comecar(FichaDaSimulacao.ORIGEM_AGORA, s.backupDeAgora())
        assertTrue(s.ativa)
        val sim = s.atual.value!!
        despesa(sim, 30_000, "Notebook simulado")
        val (antes, depois) = s.numeros()
        assertEquals(1, antes.movimentacoes)
        assertEquals(2, depois.movimentacoes)
        assertEquals(1, real.banco.sincronizacaoDao().movimentacoes().size)

        val texto = s.salvar(emptySet())
        assertTrue(texto, texto.contains("antes-da-simulacao-"))
        assertEquals(texto, s.aviso.value)
        assertEquals(1, backup.arquivos.keys.count { it.startsWith("antes-da-simulacao-") })
        assertEquals(2, real.banco.sincronizacaoDao().movimentacoes().size)
        assertFalse(s.ativa)
        assertNull(s.atual.value)
        assertEquals(1, File(contexto.filesDir, "simulacoes/aplicadas").listFiles()!!.size)
    }

    @Test fun `salvar duas vezes ao mesmo tempo grava uma vez so`(): Unit = runBlocking {
        val s = simulacoes()
        s.comecar(FichaDaSimulacao.ORIGEM_AGORA, s.backupDeAgora())
        despesa(s.atual.value!!, 30_000, "Notebook simulado")
        val textos = listOf(async(Dispatchers.IO) { s.salvar(emptySet()) }, async(Dispatchers.IO) { s.salvar(emptySet()) }).awaitAll()
        assertEquals(1, textos.toSet().size)
        assertEquals(2, real.banco.sincronizacaoDao().movimentacoes().size)
        assertEquals(1, real.banco.auditoriaDao().listarTodas().count { it.resumo.endsWith("(da simulação)") })
        assertEquals(1, backup.arquivos.keys.count { it.startsWith("antes-da-simulacao-") })
    }

    @Test fun `descartar nao toca o app e guarda as 3 ultimas`(): Unit = runBlocking {
        repeat(4) { i ->
            val s = simulacoes()
            s.comecar(FichaDaSimulacao.ORIGEM_AGORA, s.backupDeAgora())
            despesa(s.atual.value!!, 100L + i, "Teste $i")
            s.descartar()
            Thread.sleep(1_100) // carimbos de segundos diferentes
        }
        assertEquals(1, real.banco.sincronizacaoDao().movimentacoes().size)
        assertEquals(Simulacoes.MANTER, File(contexto.filesDir, "simulacoes/descartadas").listFiles()!!.size)
        assertTrue(backup.arquivos.isEmpty())
    }

    @Test fun `a simulacao sobrevive a fechar o app`(): Unit = runBlocking {
        val s = simulacoes()
        s.comecar(FichaDaSimulacao.ORIGEM_AGORA, s.backupDeAgora())
        despesa(s.atual.value!!, 30_000, "Notebook simulado")
        // Fechar o app: as consultas do container param antes de o banco fechar. Com só
        // `banco.close()`, uma consulta viva reabria o arquivo e o segundo banco não abria
        // (SQLiteCantOpenDatabaseException no CI do #102).
        s.atual.value!!.fechar()
        // O app abre de novo: a interface volta para a simulação, com o que foi feito nela.
        val depois = simulacoes()
        depois.abrirSeExistir()
        val sim = depois.atual.value
        assertNotNull(sim)
        assertEquals(2, sim!!.banco.sincronizacaoDao().movimentacoes().size)
        assertEquals(FichaDaSimulacao.ORIGEM_AGORA, depois.ficha?.origem)
    }

    @Test fun `faixa da simulacao e tela de encerrar`() {
        val s = simulacoes()
        runBlocking {
            val hoje = LocalDate.now()
            val cartao = ok(real.contas.criar(Conta("", "Cartao ficticio", Natureza.CARTAO, null, 0, hoje, limite = 500_000, diaFechamento = 5, diaVencimento = 12)))
            ok(real.compras.registrar(com.hkawzz.nkote.dados.NovaCompra(cartao, "Tenis", null, hoje, 20_000, 2, hoje.plusMonths(1))))
            s.comecar(FichaDaSimulacao.ORIGEM_AGORA, s.backupDeAgora())
            despesa(s.atual.value!!, 30_000, "Notebook simulado")
            ok(s.atual.value!!.compras.registrar(com.hkawzz.nkote.dados.NovaCompra(cartao, "Celular", null, hoje, 120_000, 10, hoje.plusMonths(1))))
        }
        regra.setContent {
            NkPayTema {
                CompositionLocalProvider(LocalContainer provides s.atual.value!!, LocalSimulacoes provides s, LocalSimulando provides true) { NkPayApp() }
            }
        }
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Simulação · nada aqui é real ainda")).fetchSemanticsNodes().isNotEmpty() }
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-simulacao-inicio.png")
        regra.onNodeWithText("Encerrar").performClick()
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("registro(s) mexido(s) na simulação.", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithText("O que você fez (2)").assertExists()
        regra.onNodeWithText("Compra “Celular” em 10 parcelas").assertExists()
        regra.onNodeWithText("Cartao ficticio").assertExists()
        regra.onNodeWithText("R$ 1.400,00").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-simulacao-encerrar.png")
    }
}
