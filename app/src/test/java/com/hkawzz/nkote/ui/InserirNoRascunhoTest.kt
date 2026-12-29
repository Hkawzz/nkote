package com.hkawzz.nkote.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import com.hkawzz.nkote.rascunhos.CartaoDeNumero
import com.hkawzz.nkote.rascunhos.LeituraDeRascunho
import com.hkawzz.nkote.rascunhos.VisaoDaFolha
import com.hkawzz.nkote.ui.rascunhos.RascunhoTela
import com.hkawzz.nkote.ui.rascunhos.TAG_FOLHA
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * v1.0.0 (item 6, ADR 0060): o número inserido aparece onde a tela está, inteiro, sem mudar a posição
 * nem o zoom da folha. O mesmo teste existe no PC. Dados fictícios.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class InserirNoRascunhoTest {
    @get:Rule val regra = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var c: AppContainer

    @Before fun montar(): Unit = runBlocking {
        c = AppContainer(
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).allowMainThreadQueries().build(),
            RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder(), pastaDosRascunhos = tmp.newFolder("rascunhos"),
        )
        assertTrue(c.contas.criar(Conta("", "Carteira ficticia", Natureza.PROPRIO, null, 123_456, LocalDate.of(2026, 12, 1))) is Resultado.Sucesso)
    }

    @After fun fechar() = c.banco.close()

    private fun conferir(vista: VisaoDaFolha, foto: String? = null) {
        val novo = c.rascunhos.novo("Plano ficticio")
        assertTrue(c.rascunhos.gravar(novo.copy(visao = vista)))
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { RascunhoTela(novo.id) {} } } }
        fun salvo() = (c.rascunhos.ler(novo.id) as LeituraDeRascunho.Ok).rascunho
        repeat(6) { n ->
            regra.waitForIdle()
            regra.onNodeWithContentDescription("Inserir número do app").performClick()
            regra.waitUntil(5_000) { regra.onAllNodes(hasText("Buscar (ex.: fatura, caixinha)")).fetchSemanticsNodes().isNotEmpty() }
            regra.onAllNodes(hasText("Carteira ficticia")).onLast().performClick()
            regra.waitForIdle()
            regra.waitUntil(8_000) { salvo().itens.size == n + 1 }
            val r = salvo()
            assertEquals("inserção ${n + 1} mudou a vista", vista, r.visao)
            val cartao = r.itens.last() as CartaoDeNumero
            val folha = regra.onNodeWithTag(TAG_FOLHA).fetchSemanticsNode().boundsInRoot
            val no = regra.onNodeWithTag("item-${cartao.id}").fetchSemanticsNode()
            val p = no.positionInRoot
            val naTela = Rect(p.x, p.y, p.x + no.size.width * vista.zoom, p.y + no.size.height * vista.zoom)
            assertTrue("inserção ${n + 1}: cartão $naTela fora da vista $folha", naTela.left >= folha.left && naTela.top >= folha.top && naTela.right <= folha.right && naTela.bottom <= folha.bottom)
        }
        foto?.let { regra.onRoot().captureRoboImage("build/outputs/roborazzi/$it.png") }
    }

    @Test fun `com zoom e longe da origem o numero aparece inteiro e a vista nao muda`() = conferir(VisaoDaFolha(-9_000f, -6_000f, 1.5f), "cel-rascunho-1-inserir")

    @Test fun `de longe tambem`() = conferir(VisaoDaFolha(2_000f, 3_000f, 0.5f))
}
