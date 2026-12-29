package com.hkawzz.nkote.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.FecharNoFim
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.NovaCompra
import com.hkawzz.nkote.dados.RelogioFalso
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.ui.credito.FaturaTela
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/** v1.0.0 (itens 11 e 12, ADR 0058): a fatura pela interface. Hoje = 01/12/2026; valores fictícios. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1500dp-xhdpi")
class PagamentoNoCartaoUiTest {
    @get:Rule(order = 0) val fim = FecharNoFim()
    @get:Rule(order = 1) val regra = createComposeRule()
    private lateinit var container: AppContainer
    private lateinit var cartao: String
    private val hoje = LocalDate.of(2026, 12, 1)
    private val jan = YearMonth.of(2027, 1)
    private val fev = YearMonth.of(2027, 2)
    private var mes by mutableStateOf(jan)

    private fun <T> ok(r: Resultado<T>) = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }

    @Before
    fun abrir() {
        container = fim.container(AppContainer(Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).build(), RelogioFalso()))
        runBlocking {
            container.categorias.garantirCategoriasIniciais()
            ok(container.contas.criar(Conta("", "Conta Exemplo", Natureza.PROPRIO, null, 100_000, LocalDate.of(2026, 11, 1))))
            cartao = ok(container.contas.criar(Conta("", "Cartão Exemplo", Natureza.CARTAO, null, 0, LocalDate.of(2026, 11, 1), limite = 200_000, diaFechamento = 5, diaVencimento = 12)))
            for ((d, v, m) in listOf(Triple("Tênis", 12_000L, jan), Triple("Mochila", 5_000L, jan), Triple("Fone", 8_000L, fev), Triple("Livro", 3_000L, fev))) {
                ok(container.compras.registrar(NovaCompra(cartao, d, null, hoje, v, 1, m.atDay(12))))
            }
        }
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides container) { key(mes) { FaturaTela(cartao, mes, {}, {}) } } } }
        esperar("Confirmar pagamento")
    }

    private fun esperar(texto: String) = regra.waitUntil(10_000) { regra.onAllNodes(hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    private fun tocar(texto: String) { regra.onNodeWithText(texto).performScrollTo().performClick(); regra.waitForIdle() }
    private fun foto(nome: String) { regra.waitForIdle(); regra.onRoot().captureRoboImage("build/outputs/roborazzi/v100-cartao-$nome.png") }
    private fun campo(rotulo: String) = regra.onNode(hasSetTextAction() and hasText(rotulo))
    private fun fatura(m: YearMonth) = container.visaoCredito.value!!.fatura(cartao, m, hoje)!!
    private fun ver(m: YearMonth, nome: String) { regra.runOnIdle { mes = m }; esperar("Fatura de ${Formatos.mes(m).lowercase()}"); esperar("Falta pagar"); foto(nome) }

    @Test
    fun `duas compras de faturas diferentes num pagamento so, e desfazer nas duas`() {
        tocar("Escolher compras")
        tocar("Tênis")
        regra.onNodeWithText("Fone").assertDoesNotExist() // começa recolhida
        tocar("Outras faturas em aberto")
        tocar("Fone")
        esperar("Total das compras escolhidas: R$ 200,00")
        esperar("Tênis, fatura de janeiro de 2027: R$ 120,00, fica paga")
        esperar("Fone, fatura de fevereiro de 2027: R$ 80,00, fica paga")
        esperar("É um pagamento só, de 2 faturas.")
        foto("1-duas-faturas")
        tocar("Pagar compras escolhidas")
        regra.waitUntil(10_000) { fatura(jan).restante == 5_000L && fatura(fev).restante == 3_000L }
        esperar("Inclui compras de fevereiro de 2027. Desfazer desfaz o pagamento inteiro")
        ver(jan, "3a-janeiro-paga")
        ver(fev, "3b-fevereiro-paga")
        esperar("Inclui compras de janeiro de 2027.")
        tocar("Desfazer")
        regra.waitUntil(10_000) { fatura(jan).restante == 17_000L && fatura(fev).restante == 11_000L }
        esperar("Pagamento desfeito.")
        ver(jan, "3c-janeiro-desfeita")
        ver(fev, "3d-fevereiro-desfeita")
        assertEquals(28_000L, container.visaoCredito.value!!.devido(cartao))
    }

    @Test
    fun `um valor menor pergunta, sem nada marcado, e desconto quita a fatura`() {
        campo("Valor pago").performTextReplacement("160,00")
        esperar("Você está pagando R$ 10,00 a menos. O que é essa diferença?")
        regra.onNodeWithText("Confirmar pagamento").assertIsNotEnabled()
        foto("2a-pergunta-um-valor")
        tocar("Pagamento parcial")
        esperar("R$ 160,00 abatidos da fatura de janeiro de 2027, sem quitar compras")
        tocar("Desconto")
        esperar("Fatura de janeiro de 2027 quitada")
        esperar("Desconto de R$ 10,00: reduz o que você deve")
        regra.onNodeWithText("Confirmar pagamento").assertIsEnabled()
        // Mudar o valor apaga a resposta.
        campo("Valor pago").performTextReplacement("150,00")
        regra.onNodeWithText("Confirmar pagamento").assertIsNotEnabled()
        tocar("Desconto")
        tocar("Confirmar pagamento")
        regra.waitUntil(10_000) { fatura(jan).status == StatusObrigacao.QUITADA }
        assertEquals(11_000L, container.visaoCredito.value!!.devido(cartao))
    }

    @Test
    fun `escolher compras com valor menor pergunta, divide e aceita correcao`() {
        tocar("Escolher compras")
        tocar("Outras faturas em aberto")
        tocar("Tênis"); tocar("Fone")
        campo("Valor pago").performTextReplacement("180,00")
        esperar("Você está pagando R$ 20,00 a menos. O que é essa diferença?")
        regra.onNodeWithText("Pagar compras escolhidas").assertIsNotEnabled()
        foto("2b-pergunta-compras")
        tocar("Desconto")
        esperar("Quanto foi de cada compra")
        esperar("Tênis, fatura de janeiro de 2027: R$ 108,00, fica paga")
        foto("2c-divisao")
        campo("Tênis (janeiro de 2027)").performTextReplacement("110,00")
        esperar("A soma das compras (R$ 182,00) não bate com o valor pago (R$ 180,00).")
        regra.onNodeWithText("Pagar compras escolhidas").assertIsNotEnabled()
        campo("Fone (fevereiro de 2027)").performTextReplacement("70,00")
        regra.onNodeWithText("Pagar compras escolhidas").assertIsEnabled()
        tocar("Pagar compras escolhidas")
        regra.waitUntil(10_000) { fatura(jan).restante == 5_000L && fatura(fev).restante == 3_000L && container.visaoCredito.value!!.devido(cartao) == 8_000L }
        assertEquals(listOf(1_000L, 1_000L), container.visaoCredito.value!!.ajustes.map { it.valor })
    }
}
