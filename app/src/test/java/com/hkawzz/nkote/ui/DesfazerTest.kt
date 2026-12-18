package com.hkawzz.nkote.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.RelogioDaSincronizacao
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.TipoMovimentacao
import com.hkawzz.nkote.ui.movimentacoes.MovimentacaoFormViewModel
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.time.LocalDate

/** v0.13 (item 7, ADR 0052): o "Desfazer" do celular. Valores e nomes fictícios. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DesfazerTest {
    @get:Rule val regra = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var c: AppContainer
    private lateinit var pix: String

    private fun <T> ok(r: Resultado<T>): T = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }
    private fun movs() = runBlocking { c.banco.sincronizacaoDao().movimentacoes().filter { it.excluidoEm == null } }

    private fun esperar(condicao: () -> Boolean) {
        repeat(200) { if (condicao()) return; ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        error("não aconteceu a tempo")
    }

    @Before fun montar(): Unit = runBlocking {
        c = AppContainer(Room.inMemoryDatabaseBuilder(contexto, NkPayBanco::class.java).allowMainThreadQueries().build(), RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder())
        c.categorias.garantirCategoriasIniciais()
        pix = ok(c.contas.criar(Conta("", "Pix ficticio", Natureza.PROPRIO, null, 50_000, LocalDate.of(2026, 12, 1))))
    }

    @After fun fechar() = c.banco.close()

    @Test fun `lancar pelo formulario oferece desfazer, e desfazer exclui`(): Unit = runBlocking {
        val vm = MovimentacaoFormViewModel(c, null, pix)
        vm.valorTexto = "12,00"
        vm.descricao = "Padaria"
        var terminou = false
        vm.salvar { terminou = true }
        esperar { terminou }
        val oferta = c.desfazer.oferta.value
        assertNotNull(oferta)
        assertEquals("Despesa lançada", oferta!!.texto)
        assertEquals(1, movs().size)
        ok(oferta.acao(c) as Resultado<*>)
        assertEquals(0, movs().size)
    }

    @Test fun `editar pelo formulario e desfazer volta o valor de antes`(): Unit = runBlocking {
        val id = ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 12, 10), 1_200, pix, null, null, "Mercado")))
        val vm = MovimentacaoFormViewModel(c, id, null)
        esperar { vm.carregado }
        vm.valorTexto = "99,00"
        var terminou = false
        vm.salvar { terminou = true }
        esperar { terminou }
        assertEquals(9_900L, c.movimentacoes.buscar(id)!!.valor)
        val oferta = c.desfazer.oferta.value!!
        assertEquals("Alterações salvas", oferta.texto)
        oferta.acao(c)
        assertEquals(1_200L, c.movimentacoes.buscar(id)!!.valor)
    }

    @Test fun `a barra mostra Desfazer por 8 segundos e desfaz ao tocar`() {
        val id = runBlocking { ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 12, 10), 1_200, pix, null, null, "Mercado"))) }
        // Relógio na mão: com ele andando sozinho, os 8 s passam na hora.
        regra.mainClock.autoAdvance = false
        regra.setContent {
            NkPayTema {
                val host = remember { SnackbarHostState() }
                BarraDeDesfazer(c, host)
                Box(Modifier.fillMaxSize()) { SnackbarHost(host, Modifier.align(Alignment.BottomCenter)) }
            }
        }
        c.desfazer.oferecer("Despesa lançada") { movimentacoes.excluir(id) }
        regra.mainClock.advanceTimeBy(1_000)
        regra.onNodeWithText("Desfazer").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-desfazer.png")
        regra.onNodeWithText("Desfazer").performClick()
        var voltas = 0
        while (regra.onAllNodes(hasText("Desfeito")).fetchSemanticsNodes().isEmpty() && voltas++ < 30) {
            regra.mainClock.advanceTimeBy(50); Thread.sleep(30)
        }
        regra.onNodeWithText("Desfeito").assertExists()
        assertEquals(0, movs().size)
        assertNull(c.desfazer.oferta.value)
    }

    @Test fun `sem tocar, a oferta some depois de 8 segundos`() {
        regra.mainClock.autoAdvance = false
        regra.setContent {
            NkPayTema {
                val host = remember { SnackbarHostState() }
                BarraDeDesfazer(c, host)
                SnackbarHost(host)
            }
        }
        c.desfazer.oferecer("Conta criada") { Resultado.Sucesso(Unit) }
        regra.mainClock.advanceTimeBy(1_000)
        regra.onNodeWithText("Conta criada").assertExists()
        regra.mainClock.advanceTimeBy(Desfazedor.DURACAO_MS)
        regra.waitForIdle()
        regra.onNodeWithText("Conta criada").assertDoesNotExist()
        assertNull(c.desfazer.oferta.value)
    }
}
