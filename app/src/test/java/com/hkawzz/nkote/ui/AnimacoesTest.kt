package com.hkawzz.nkote.ui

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
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.RelogioDaSincronizacao
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * v0.13 (item 9, ADR 0054): quadros da animação de abrir uma tela (Mais → Contas e carteiras), para
 * as capturas de antes e depois. Dados fictícios.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AnimacoesTest {
    @get:Rule val regra = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var c: AppContainer

    @Before fun montar(): Unit = runBlocking {
        c = AppContainer(Room.inMemoryDatabaseBuilder(contexto, NkPayBanco::class.java).allowMainThreadQueries().build(), RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder())
        c.categorias.garantirCategoriasIniciais()
        c.contas.criar(Conta("", "Carteira ficticia", Natureza.PROPRIO, null, 25_000, LocalDate.of(2026, 12, 1)))
    }

    @After fun fechar() = c.banco.close()

    @Test fun `quadros de abrir uma tela`() {
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { NkPayApp() } } }
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Mais")).fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithText("Mais").performClick()
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Contas e carteiras")).fetchSemanticsNodes().isNotEmpty() }
        regra.waitForIdle()
        regra.mainClock.autoAdvance = false
        regra.onNodeWithText("Contas e carteiras").performClick()
        var t = 0L
        for (ms in listOf(0L, 50L, 100L, 150L, 200L, 300L)) {
            regra.mainClock.advanceTimeBy(ms - t)
            t = ms
            regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-animacao-$ms.png")
        }
        regra.mainClock.autoAdvance = true
    }
}
