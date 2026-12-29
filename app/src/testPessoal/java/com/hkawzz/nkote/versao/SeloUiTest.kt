package com.hkawzz.nkote.versao

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.AoLigar
import com.hkawzz.nkote.dados.InfoDaBase
import com.hkawzz.nkote.dados.MotivoDaBase
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.RelogioDaSincronizacao
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dados.ResumoDosDados
import com.hkawzz.nkote.dados.Sincronizador
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.NkPayApp
import com.hkawzz.nkote.ui.theme.NkPayTema
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** v0.13 (itens 2 e 4): o selo e a faixa na Início e a tela de conflito. Nomes e valores fictícios. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SeloUiTest {
    @get:Rule val regra = createComposeRule()
    private lateinit var banco: NkPayBanco
    private lateinit var c: AppContainer
    private val pasta = LigarNoCelularTest.PastaNaMemoria()

    @Before
    fun abrir() {
        banco = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).build()
        c = AppContainer(banco, RelogioDaSincronizacao(RelogioDoSistema))
        runBlocking {
            c.categorias.garantirCategoriasIniciais()
            c.contas.criar(Conta("", "Banco Ficticio", Natureza.PROPRIO, null, 152_000, LocalDate.of(2026, 12, 1)))
            val s = Sincronizador(banco, c.relogio, pasta)
            s.ligar("celular") { c.backup.exportar(it, marcarComoUltimo = false) }
            s.sincronizar()
        }
    }

    @After fun fechar() {
        SincronizacaoPessoal.baseNova.value = null
        SincronizacaoPessoal.buscando.value = 0
        banco.close()
    }

    @Test
    fun `selo e faixa da base nova na Inicio`() {
        SincronizacaoPessoal.baseNova.value = InfoDaBase(
            baseId = "outra", dispositivoId = "pc-bbbb2222", versaoBanco = 12, criadoEm = System.currentTimeMillis(), arquivo = "x.nkote", sha256 = "0", motivo = MotivoDaBase.ZERO,
        )
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { NkPayApp() } } }
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("O PC começou do zero")).fetchSemanticsNodes().isNotEmpty() }
        // Nenhum PC apareceu ainda e o celular já enviou a base: "Enviado".
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Sincronizado", substring = true) or hasText("Enviado", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-inicio-selo-e-faixa.png")
    }

    @Test
    fun `o selo mostra Buscando enquanto espera a pasta`() {
        regra.setContent { NkPayTema { CompositionLocalProvider(LocalContainer provides c) { NkPayApp() } } }
        fun tem(t: String) = regra.onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().isNotEmpty()
        regra.waitUntil(10_000) { tem("Sincronizado") || tem("Enviado") }
        SincronizacaoPessoal.buscando.value = 1
        regra.waitUntil(10_000) { tem("Buscando…") }
        regra.mainClock.autoAdvance = false
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v100-inicio-buscando.png")
        regra.mainClock.autoAdvance = true
        SincronizacaoPessoal.buscando.value = 0
        regra.waitUntil(10_000) { !tem("Buscando…") && (tem("Sincronizado") || tem("Enviado")) }
    }

    @Test
    fun `tela de conflito`() {
        val agora = System.currentTimeMillis()
        val cf = AoLigar.Conflito(
            InfoDaBase(baseId = "b", dispositivoId = "pc-1a2b3c4d", versaoBanco = 12, criadoEm = agora, arquivo = "x.nkote", sha256 = "0"),
            ByteArray(0),
            ResumoDosDados("este celular", agora - 600_000, 1_287, 1_204_517),
            ResumoDosDados("pc-1a2b3c4d", agora - 3_600_000, 42, 315_090),
        )
        regra.setContent { NkPayTema { DialogoDeConflito(cf, false, {}, {}, {}, {}) } }
        regra.waitUntil(10_000) { regra.onAllNodes(hasText("Os dois têm dados diferentes")).fetchSemanticsNodes().isNotEmpty() }
        captureScreenRoboImage("build/outputs/roborazzi/v13-conflito.png")
    }
}
