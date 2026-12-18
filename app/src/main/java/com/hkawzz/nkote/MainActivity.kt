package com.hkawzz.nkote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import com.hkawzz.nkote.ui.LocalSimulacoes
import com.hkawzz.nkote.ui.LocalSimulando
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.NkPayApp
import com.hkawzz.nkote.ui.theme.NkPayTema

/** A única Activity do app. Toda a interface é desenhada em Compose. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Barras do sistema escuras com ícones claros, combinando com o tema único.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val aplicacao = application as NkPayAplicacao
        val container = aplicacao.container
        setContent {
            // v0.13 (item 5): com uma simulação aberta, a interface usa o banco dela. Trocar de banco
            // recria a navegação inteira (key), para nenhuma tela ficar com o container antigo.
            val simulacao by aplicacao.simulacoes.atual.collectAsState()
            NkPayTema {
                key(simulacao) {
                    CompositionLocalProvider(
                        LocalContainer provides (simulacao ?: container),
                        LocalSimulacoes provides aplicacao.simulacoes,
                        LocalSimulando provides (simulacao != null),
                    ) {
                        NkPayApp()
                    }
                }
            }
        }
    }
}
