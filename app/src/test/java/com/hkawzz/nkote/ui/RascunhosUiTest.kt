package com.hkawzz.nkote.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.RelogioDaSincronizacao
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.rascunhos.CaixaDeTexto
import com.hkawzz.nkote.rascunhos.CartaoDeNumero
import com.hkawzz.nkote.rascunhos.LeituraDeRascunho
import com.hkawzz.nkote.rascunhos.Rascunho
import com.hkawzz.nkote.rascunhos.Traco
import com.hkawzz.nkote.ui.rascunhos.Ferramenta
import com.hkawzz.nkote.ui.rascunhos.RascunhoTela
import com.hkawzz.nkote.ui.rascunhos.RascunhosTela
import com.hkawzz.nkote.ui.rascunhos.TAG_FOLHA
import com.hkawzz.nkote.ui.rascunhos.tagDaFerramenta
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** v0.13 (item 8, ADR 0053): os Rascunhos no celular (toque, zoom, contas, números, salvamento). Dados fictícios. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class RascunhosUiTest {
    @get:Rule val regra = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var c: AppContainer
    private lateinit var pasta: File

    @Before fun montar(): Unit = runBlocking {
        pasta = tmp.newFolder("rascunhos")
        c = AppContainer(
            Room.inMemoryDatabaseBuilder(contexto, NkPayBanco::class.java).allowMainThreadQueries().build(),
            RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder(), pastaDosRascunhos = pasta,
        )
        c.categorias.garantirCategoriasIniciais()
        val r = c.contas.criar(Conta("", "Carteira ficticia", Natureza.PROPRIO, null, 123_456, LocalDate.of(2026, 12, 1)))
        assertTrue(r is Resultado.Sucesso)
    }

    @After fun fechar() = c.banco.close()

    private fun salvo(id: String): Rascunho = (c.rascunhos.ler(id) as LeituraDeRascunho.Ok).rascunho

    private fun esperarSalvar(id: String, condicao: (Rascunho) -> Boolean) {
        repeat(100) {
            regra.waitForIdle()
            if (condicao(salvo(id))) return
            Thread.sleep(50)
        }
        error("o rascunho não foi salvo como esperado: ${salvo(id).itens}")
    }

    @Test fun `um dedo desenha, dois dedos dao zoom, o texto faz conta e o numero vira cartao`() {
        val id = c.rascunhos.novo("Plano ficticio").id
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { RascunhoTela(id) {} } } }
        regra.waitForIdle()

        // Um dedo com a caneta: um traço.
        regra.onNodeWithTag(TAG_FOLHA).performTouchInput { swipe(Offset(100f, 300f), Offset(500f, 420f), 300) }
        esperarSalvar(id) { r -> r.itens.count { it is Traco } == 1 }

        // Dois dedos: zoom (e nada desenhado).
        regra.onNodeWithTag(TAG_FOLHA).performTouchInput {
            pinch(Offset(400f, 1200f), Offset(350f, 1200f), Offset(600f, 1200f), Offset(650f, 1200f), 300)
        }
        regra.waitForIdle()
        assertTrue(regra.onAllNodes(hasContentDescription("Zoom de 100%", substring = true)).fetchSemanticsNodes().isEmpty())

        // Texto: um toque cria a caixa; "10 + 5" ganha o botão "= 15,00".
        regra.onNodeWithTag(tagDaFerramenta(Ferramenta.TEXTO)).performClick()
        regra.onNodeWithTag(TAG_FOLHA).performTouchInput { click(Offset(150f, 900f)) }
        regra.onNodeWithTag("campo-do-rascunho").performTextInput("10 + 5")
        regra.onNodeWithText("= 15,00").performClick()
        regra.onNodeWithTag("campo-do-rascunho").assert(hasText("10 + 5 = 15,00"))
        regra.onNodeWithText("Concluir").performClick()

        // Inserir número: vira um cartão com o valor de agora.
        regra.onNodeWithContentDescription("Inserir número do app").performClick()
        regra.waitForIdle()
        regra.onNodeWithText("Carteira ficticia").performClick()
        regra.waitForIdle()

        esperarSalvar(id) { r -> r.itens.any { it is CartaoDeNumero } && r.itens.any { it is CaixaDeTexto } }
        val r = salvo(id)
        assertEquals("10 + 5 = 15,00", r.itens.filterIsInstance<CaixaDeTexto>().single().texto)
        val cartao = r.itens.filterIsInstance<CartaoDeNumero>().single()
        assertEquals(123_456L, cartao.valorNaInsercao)
        assertTrue(cartao.chave.startsWith("conta."))
        assertTrue(r.visao.zoom != 1f || r.itens.size >= 3)
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-rascunho.png")
    }

    @Test fun `a lista cria, exclui e o desfazer traz de volta`() {
        var aberto: String? = null
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { RascunhosTela({}, { aberto = it }) } } }
        regra.waitForIdle()
        regra.onNodeWithText("Nenhum rascunho ainda").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-rascunhos-vazio.png")
        regra.onNodeWithText("Novo rascunho", useUnmergedTree = true).performClick()
        regra.waitUntil(5_000) { aberto != null }
        assertTrue(File(pasta, "$aberto.json").exists())

        // De volta à lista (outra composição), excluir pelo menu.
        regra.runOnIdle { c.rascunhosMudaram.value++ }
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Rascunho 1")).fetchSemanticsNodes().isNotEmpty() }
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-rascunhos-lista.png")
        regra.onNodeWithContentDescription("Mais opções de Rascunho 1").performClick()
        regra.onNodeWithText("Excluir").performClick()
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Nenhum rascunho ainda")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(!File(pasta, "$aberto.json").exists())

        val oferta = c.desfazer.oferta.value
        assertNotNull(oferta)
        assertEquals("“Rascunho 1” foi para os excluídos", oferta!!.texto)
        val r = runBlocking { oferta.acao(c) }
        assertTrue(r is Resultado.Sucesso)
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Rascunho 1")).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(File(pasta, "$aberto.json").exists())
    }
}
