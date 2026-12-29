package com.hkawzz.nkote.versao

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.FecharNoFim
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.NovaCompra
import com.hkawzz.nkote.dados.RelogioFalso
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.BancoNotificacao
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** v1.0.0 (item 12, ADR 0058): "Foi para pagar uma conta" faz a mesma pergunta na fatura. Valores fictícios. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1200dp-xhdpi")
class PagarFaturaPelaNotificacaoTest {
    @get:Rule(order = 0) val fim = FecharNoFim()

    /**
     * Com o despachante padrão do teste, a consulta da tela gravava o resultado na linha de execução do
     * banco enquanto a tela se desenhava, e às vezes a tela ficava em "Carregando…". No app, o resultado
     * volta sempre pela linha principal; este despachante faz o mesmo aqui.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule(order = 1) val regra = createComposeRule(effectContext = kotlinx.coroutines.test.StandardTestDispatcher())

    private fun <T> ok(r: Resultado<T>) = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }
    private fun esperar(texto: String) = regra.waitUntil(10_000) { regra.onAllNodes(hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `saiu menos que a fatura - pergunta com o total das faturas ate ela, e desconto quita`() {
        val c = fim.container(AppContainer(Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).build(), RelogioFalso()))
        lateinit var cartao: String
        val id = runBlocking {
            c.categorias.garantirCategoriasIniciais()
            val conta = ok(c.contas.criar(Conta("", "Bradesco", Natureza.PROPRIO, null, 100_000, LocalDate.of(2026, 9, 1))))
            cartao = ok(c.contas.criar(Conta("", "Cartão Exemplo", Natureza.CARTAO, null, 0, LocalDate.of(2026, 9, 1), diaFechamento = 5, diaVencimento = 12)))
            ok(c.compras.registrar(NovaCompra(cartao, "Fone", null, LocalDate.of(2026, 11, 1), 10_000, 1, LocalDate.of(2026, 11, 12))))
            ok(c.compras.registrar(NovaCompra(cartao, "Tênis", null, LocalDate.of(2026, 11, 20), 20_000, 1, LocalDate.of(2026, 12, 12))))
            c.notificacoes.salvarBanco(BancoNotificacao.BRADESCO, true, conta, null, null)
            c.notificacoes.receber("com.bradesco", "1", "Pix enviado", "Você enviou um Pix de R$ 290,00 pra Cartão Exemplo", System.currentTimeMillis())
            c.notificacoes.observarPendentes().first().single().id
        }
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { PagarContaTela(id) {} } } }
        esperar("Fatura Cartão Exemplo (12/2026)")
        regra.onNodeWithText("Fatura Cartão Exemplo (12/2026)").performClick()
        esperar("Inclui R$ 100,00 de faturas anteriores em aberto")
        esperar("Saiu R$ 10,00 a menos que o restante. O que é a diferença?")
        regra.onNodeWithText("Aprovar como pagamento").assertIsNotEnabled()
        regra.onNodeWithText("Desconto").performScrollTo().performClick()
        regra.onNodeWithText("Aprovar como pagamento").performScrollTo().performClick()
        regra.waitUntil(10_000) { c.visaoCredito.value!!.devido(cartao) == 0L }
        assertTrue(c.visaoCredito.value!!.invarianteFecha(cartao, LocalDate.of(2026, 12, 1)))
    }
}
