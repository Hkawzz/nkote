package com.hkawzz.nkote.atualizador

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.hkawzz.nkote.ui.theme.NkPayTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** v0.13 (item 11): a seção "Atualizações" com uma fonte de mentira (sem rede e sem pasta). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class AtualizacoesUiTest {
    @get:Rule val regra = createComposeRule()
    private val contexto = ApplicationProvider.getApplicationContext<Context>()

    private class FonteDeMentira(val oferta: Oferta?) : FonteDeAtualizacao {
        override val onde = "na fonte de teste"
        override suspend fun procurar() = oferta
        override suspend fun baixar(oferta: Oferta, destino: File, progresso: (Long, Long?) -> Unit) = error("não baixa no teste")
    }

    private fun mostrar(oferta: Oferta?) {
        val prefs = PreferenciasDaAtualizacao(contexto, automaticoPorPadrao = false)
        val a = Atualizador(contexto, FonteDeMentira(oferta))
        regra.setContent {
            NkPayTema {
                Surface { Box(Modifier.fillMaxSize().padding(20.dp)) { SecaoDeAtualizacao(a, prefs, "As versões novas saem nas Releases do NKote no GitHub.", "Procurar sozinho uma vez por dia") } }
            }
        }
    }

    @Test fun `acha a versao nova e oferece baixar`() {
        mostrar(Oferta("99.0.0", 990000, "NKote-v99.0.0.apk", null, 14_000_000))
        regra.onNodeWithText("Procurar atualização").performClick()
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Baixar e atualizar")).fetchSemanticsNodes().isNotEmpty() }
        regra.onNodeWithText("Versão 99.0.0 disponível. 13,4 MB").assertExists()
        regra.onRoot().captureRoboImage("build/outputs/roborazzi/v13-atualizacao-disponivel.png")
    }

    @Test fun `em dia e nada publicado`() {
        mostrar(Oferta("0.0.1", 1, "NKote-v0.0.1.apk"))
        regra.onNodeWithText("Procurar atualização").performClick()
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Você já tem a versão mais nova (0.0.1).")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `nada publicado`() {
        mostrar(null)
        regra.onNodeWithText("Procurar atualização").performClick()
        regra.waitUntil(5_000) { regra.onAllNodes(hasText("Nenhuma versão publicada na fonte de teste.")).fetchSemanticsNodes().isNotEmpty() }
    }
}
