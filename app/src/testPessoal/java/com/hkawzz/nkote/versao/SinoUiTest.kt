package com.hkawzz.nkote.versao

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.FecharNoFim
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.RelogioFalso
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dominio.BancoNotificacao
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.NkPayApp
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** v0.9 (item 10): versão pessoal: o sino na Início, a lista de pré-registros e aprovar. Nomes e valores fictícios. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SinoUiTest {
    // v1.0.0 (item 10): o banco fecha depois de a tela sair (FecharNoFim por fora da regra do Compose).
    @get:Rule(order = 0) val fim = FecharNoFim()
    @get:Rule(order = 1) val regra = createComposeRule()
    private lateinit var banco: NkPayBanco
    private lateinit var c: AppContainer

    @Before
    fun abrir() {
        banco = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).build()
        c = fim.container(AppContainer(banco, RelogioFalso()))
        runBlocking {
            c.categorias.garantirCategoriasIniciais()
            val conta = (c.contas.criar(Conta("", "Bradesco", Natureza.PROPRIO, null, 10_000, LocalDate.of(2026, 11, 1))) as Resultado.Sucesso).valor
            c.notificacoes.salvarBanco(BancoNotificacao.BRADESCO, true, conta, null, null)
            c.notificacoes.receber("com.bradesco", "1", "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano de Tal", System.currentTimeMillis())
        }
    }

    @Test
    fun `sino mostra o pendente e aprovar cria a entrada`() {
        assertTrue(RecursosDaVersao.LE_NOTIFICACOES)
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { NkPayApp() } } }
        regra.waitUntil(10_000) { regra.onAllNodes(androidx.compose.ui.test.hasContentDescription("Pré-registros (1)")).fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithContentDescription("Pré-registros (1)").performClick()
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Fulano de Tal")).fetchSemanticsNodes().isNotEmpty() }
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v09-pre-registros.png")
        regra.onNodeWithText("Aprovar").performClick()
        regra.waitUntil(10_000) { runBlocking { banco.preRegistroDao().pendentes() }.isEmpty() }
        val movs = runBlocking { banco.backupDao().movimentacoes() }
        assertEquals(listOf("ENTRADA"), movs.map { it.tipo })
        assertEquals(356L, movs.single().valorCentavos)
    }

    /** v0.12 (item 4.2): ignorar pede confirmação, vai para o histórico e volta com "Trazer de volta". */
    @Test
    fun `ignorar confirma e o historico traz de volta`() {
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { NkPayApp() } } }
        regra.waitUntil(10_000) { regra.onAllNodes(androidx.compose.ui.test.hasContentDescription("Pré-registros (1)")).fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithContentDescription("Pré-registros (1)").performClick()
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Ignorar")).fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithText("Ignorar").performClick()
        regra.onNodeWithText("Ignorar esta notificação?").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v012-ignorar-confirma.png")
        // O botão do diálogo (o da lista fica atrás dele).
        regra.onAllNodes(hasText("Ignorar")).let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        regra.waitUntil(10_000) { runBlocking { banco.preRegistroDao().pendentes() }.isEmpty() }
        assertEquals("ignorar não apaga", "IGNORADO", runBlocking { c.notificacoes.observarHistorico().first() }.single().status)

        regra.onNodeWithText("Histórico").performClick()
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Trazer de volta")).fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithText("Ignorada").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v012-historico.png")
        regra.onNodeWithText("Trazer de volta").performClick()
        regra.waitUntil(10_000) { runBlocking { banco.preRegistroDao().pendentes() }.size == 1 }
        assertTrue(runBlocking { banco.backupDao().movimentacoes() }.isEmpty())
    }
}
