package com.hkawzz.nkote.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.RelogioFalso
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import com.hkawzz.nkote.dominio.ContaFixa
import com.hkawzz.nkote.dominio.Obrigacao
import com.hkawzz.nkote.dominio.OrigemObrigacao
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** v0.6 (7.6): o assistente Preparar mês pela interface. Dados fictícios. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class PrepararMesUiTest {
    @get:Rule val regra = createComposeRule()
    private lateinit var banco: NkPayBanco
    private lateinit var container: AppContainer

    @Before
    fun abrir() {
        banco = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).build()
        container = AppContainer(banco, RelogioFalso())
        runBlocking {
            container.categorias.garantirCategoriasIniciais()
            container.contasFixas.criar(ContaFixa("", "Aluguel", 100_000, 10))
            container.contasFixas.criar(ContaFixa("", "Internet", 9_990, 15))
            container.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Conserto", 25_000, LocalDate.of(2026, 10, 15), YearMonth.of(2026, 10)))
            // v1.0.0: uma conta de novembro que só vence em dezembro (não está atrasada) e uma sem vencimento.
            container.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Seguro", 30_000, LocalDate.of(2026, 12, 6), YearMonth.of(2026, 11)))
            container.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Presente", 8_000, null, YearMonth.of(2026, 11)))
        }
    }

    @After fun fechar() = banco.close()

    private fun esperar(texto: String) = regra.waitUntil(10_000) { regra.onAllNodes(hasText(texto)).fetchSemanticsNodes().isNotEmpty() }
    private fun foto(nome: String) { regra.waitForIdle(); regra.onRoot().captureRoboImage("build/outputs/roborazzi/$nome.png") }

    @Test
    fun prepararDezembro() {
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides container) { NkPayApp() } } }
        regra.onAllNodesWithText("A pagar").onFirst().performClick()
        esperar("Há contas fixas que ainda não entraram neste mês. Nada é gravado antes de confirmar.")
        assertEquals(1, regra.onAllNodes(hasText("Preparar dezembro de 2026")).fetchSemanticsNodes().size)
        foto("v06-apagar-sugestao")
        regra.onNodeWithText("Preparar dezembro de 2026").performScrollTo().performClick()
        esperar("Passo 1 de 4 · Contas fixas")
        esperar("Valor de Internet")
        regra.onNode(hasSetTextAction() and hasText("Valor de Internet")).performTextClearance()
        regra.onNode(hasSetTextAction() and hasText("Valor de Internet")).performTextInput("12000")
        foto("v06-preparar-1-fixas")
        regra.onNodeWithText("Próximo").performClick()
        esperar("Passo 2 de 4 · Parcelas previstas")
        regra.onNodeWithText("Próximo").performClick()
        esperar("Passo 3 de 4 · O que falta pagar de antes")
        esperar("Conserto")
        foto("v06-preparar-3-pendencias")
        // Só conferência: nada para marcar, e "venceu" só na que já venceu.
        assertEquals(0, regra.onAllNodes(androidx.compose.ui.test.isToggleable()).fetchSemanticsNodes().size)
        esperar("15/10/2026 · venceu há 47 dias · outubro de 2026")
        esperar("06/12/2026 · vence em 5 dias · novembro de 2026")
        esperar("Sem vencimento · novembro de 2026")
        regra.onNodeWithText("Próximo").performClick()
        esperar("Passo 4 de 4 · Revisão")
        for (t in listOf("Contas do mês", "Parcelas do mês", "O que falta de antes")) esperar(t)
        esperar("Atrasadas: R$ 250,00"); esperar("Ainda não venceram: R$ 300,00"); esperar("Sem vencimento: R$ 80,00")
        // 1.000,00 + 120,00 das fixas + 630,00 de antes.
        esperar("Falta pagar em dezembro de 2026")
        esperar("R$ 1.750,00")
        foto("v06-preparar-4-revisao")
        // Nada foi gravado antes de confirmar.
        assertEquals(3, container.visaoAPagar.value!!.obrigacoes.size)
        regra.onNodeWithText("Confirmar").performClick()
        esperar("Dezembro de 2026 preparado: 2 contas fixas lançadas.")
        esperar("R$ 1.750,00") // o mesmo total da revisão, agora em "Falta pagar"
        foto("v06-apagar-preparado")
        val v = container.visaoAPagar.value!!
        val dez = v.doMes(YearMonth.of(2026, 12), LocalDate.of(2026, 12, 1))
        assertEquals(setOf("Aluguel", "Internet"), dez.map { it.obrigacao.descricao }.toSet())
        assertEquals(12_000L, dez.single { it.obrigacao.descricao == "Internet" }.obrigacao.valorPrevisto)
    }

    /** v1.0.0 (regra 7.6): as seções vistas em fevereiro, com contas já levadas antes. Hoje = 01/12/2026. */
    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun secoesVistasEmFevereiro() {
        val fev = YearMonth.of(2027, 2)
        runBlocking {
            val o = container.obrigacoes
            val seguro = (o.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Seguro de janeiro", 45_000, LocalDate.of(2027, 1, 10), YearMonth.of(2027, 1))) as com.hkawzz.nkote.dados.Resultado.Sucesso).valor
            o.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Matrícula", 40_000, LocalDate.of(2027, 2, 5), fev))
            container.prepararMes.confirmar(fev, emptyList(), listOf(seguro)) // marcação antiga ("levada")
        }
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides container) { NkPayApp() } } }
        regra.onAllNodesWithText("A pagar").onFirst().performClick()
        esperar("Dezembro de 2026")
        repeat(2) { regra.onNodeWithContentDescription("Próximo mês").performClick(); regra.waitForIdle() }
        esperar("De meses anteriores, a vencer")
        foto("v10-a-pagar-fevereiro")
        assertEquals(1, regra.onAllNodes(hasText("Seguro de janeiro")).fetchSemanticsNodes().size)
        esperar("10/01/2027 · vence em 40 dias · janeiro de 2027")
        val y = { t: String -> regra.onAllNodes(hasText(t)).fetchSemanticsNodes().first().boundsInRoot.top }
        val ordem = listOf("Atrasadas", "Conserto", "De meses anteriores, a vencer", "Seguro de janeiro", "Sem vencimento, de meses anteriores", "Presente", "Deste mês", "Matrícula").map(y)
        assertEquals(ordem.sorted(), ordem)
        assertEquals(1, runBlocking { banco.backupDao().pendenciasLevadas() }.size)
    }
}
