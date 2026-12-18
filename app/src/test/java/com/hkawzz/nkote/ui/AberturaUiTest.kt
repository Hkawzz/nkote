package com.hkawzz.nkote.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.RelogioDaSincronizacao
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.novidades.LeitorDeNovidades
import com.hkawzz.nkote.ui.novidades.NovidadesFolha
import com.hkawzz.nkote.ui.novidades.doApp
import com.hkawzz.nkote.ui.novidades.PrimeiroUsoTela
import com.hkawzz.nkote.ui.theme.LocalAnimacoesReduzidas
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** v0.13 (itens 9 e 10, ADRs 0054 e 0055): boas-vindas, Novidades e "Remover animações". */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AberturaUiTest {
    @get:Rule val regra = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `as boas-vindas tem 4 telas e terminam em Comecar ou no backup`() {
        var terminou = false
        var restaurar = false
        regra.setContent { NkPayTema { PrimeiroUsoTela(aoTerminar = { terminou = true }, aoRestaurar = { restaurar = true }) } }
        regra.onNodeWithText("Seu dinheiro, do seu jeito").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-boas-vindas-1.png")
        repeat(3) { regra.onNodeWithText("Próximo").performClick(); regra.waitForIdle() }
        regra.onNodeWithText("Guarde um backup").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-boas-vindas-4.png")
        regra.onNodeWithText("Já tenho um backup").performClick()
        assertTrue(restaurar)
        regra.onNodeWithText("Começar").performClick()
        assertTrue(terminou)
    }

    @Test fun `a folha de Novidades vem do APK`() {
        val n = LeitorDeNovidades.doApp(contexto, com.hkawzz.nkote.BuildConfig.FLAVOR)
        assertNotNull("o build não pôs assets/novidades.md no APK", n)
        var fechou = false
        regra.setContent { NkPayTema { NovidadesFolha(n!!) { fechou = true } } }
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Novidades da versão ${n!!.versao}")).fetchSemanticsNodes().isNotEmpty() }
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-novidades-${com.hkawzz.nkote.BuildConfig.FLAVOR}.png")
        regra.onNodeWithTag("novidades").performScrollToNode(hasText("Entendi"))
        regra.onNodeWithText("Entendi").performClick()
        assertTrue(fechou)
    }

    @Test fun `com Remover animacoes, abrir uma tela nao anima`() {
        Settings.Global.putFloat(contexto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        try {
            val c = AppContainer(Room.inMemoryDatabaseBuilder(contexto, NkPayBanco::class.java).allowMainThreadQueries().build(), RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder())
            runBlocking { c.categorias.garantirCategoriasIniciais(); c.contas.criar(Conta("", "Carteira ficticia", Natureza.PROPRIO, null, 25_000, LocalDate.of(2026, 12, 1))) }
            var reduzidas: Boolean? = null
            regra.setContent {
                NkPayTema {
                    reduzidas = LocalAnimacoesReduzidas.current
                    CompositionLocalProvider(LocalContainer provides c) { NkPayApp() }
                }
            }
            regra.waitUntil(10_000) { regra.onAllNodes(hasText("Mais")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(true, reduzidas)
            regra.onNodeWithText("Mais").performClick()
            regra.waitUntil(10_000) { regra.onAllNodes(hasText("Contas e carteiras")).fetchSemanticsNodes().isNotEmpty() }
            regra.waitForIdle()
            regra.mainClock.autoAdvance = false
            regra.onNodeWithText("Contas e carteiras").performClick()
            regra.mainClock.advanceTimeByFrame()
            regra.mainClock.advanceTimeByFrame()
            // Logo no começo, a tela nova já está inteira, no lugar final (sem deslizar).
            regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-animacao-reduzida.png")
            val logo = regra.onNodeWithText("Carteira ficticia").fetchSemanticsNode().boundsInRoot.left
            regra.mainClock.autoAdvance = true
            regra.waitForIdle()
            assertEquals(regra.onNodeWithText("Carteira ficticia").fetchSemanticsNode().boundsInRoot.left, logo, 0.5f)
            c.banco.close()
        } finally {
            Settings.Global.putFloat(contexto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
    }
}
