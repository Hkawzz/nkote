package com.hkawzz.nkote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.key
import kotlinx.coroutines.flow.first
import com.hkawzz.nkote.ui.novidades.doApp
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
        // v0.13 (item 10, ADR 0055): boas-vindas no primeiro uso; "Novidades" uma vez por versão.
        val marcas = com.hkawzz.nkote.ui.novidades.MarcasDaAbertura(this)
        val versao = BuildConfig.VERSION_NAME
        val novidades = com.hkawzz.nkote.novidades.LeitorDeNovidades.doApp(this, BuildConfig.FLAVOR)
        setContent {
            var abertura by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.hkawzz.nkote.novidades.Abertura?>(null) }
            var rotaPendente by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                val temDados = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { container.contas.observar().first().isNotEmpty() }.getOrDefault(true)
                }
                val a = com.hkawzz.nkote.novidades.decidirAbertura(marcas.primeiroUsoVisto, marcas.novidadesVistas, versao, temDados, novidades != null)
                if (a == com.hkawzz.nkote.novidades.Abertura.NADA && temDados) marcas.marcarQueTemDados()
                abertura = a
            }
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
                        when {
                            abertura == null -> androidx.compose.foundation.layout.Box(
                                androidx.compose.ui.Modifier.fillMaxSize().background(com.hkawzz.nkote.ui.theme.Fundo),
                            )
                            abertura == com.hkawzz.nkote.novidades.Abertura.PRIMEIRO_USO && simulacao == null ->
                                com.hkawzz.nkote.ui.novidades.PrimeiroUsoTela(
                                    aoTerminar = { marcas.marcarPrimeiroUso(versao); abertura = com.hkawzz.nkote.novidades.Abertura.NADA },
                                    aoRestaurar = {
                                        marcas.marcarPrimeiroUso(versao)
                                        rotaPendente = com.hkawzz.nkote.ui.Rotas.BACKUP
                                        abertura = com.hkawzz.nkote.novidades.Abertura.NADA
                                    },
                                )
                            else -> NkPayApp(abrirRota = rotaPendente, aoAbrirRota = { rotaPendente = null })
                        }
                        if (abertura == com.hkawzz.nkote.novidades.Abertura.NOVIDADES && simulacao == null && novidades != null) {
                            com.hkawzz.nkote.ui.novidades.NovidadesFolha(novidades) {
                                marcas.marcarNovidades(versao)
                                abertura = com.hkawzz.nkote.novidades.Abertura.NADA
                            }
                        }
                    }
                }
            }
        }
    }
}
