package com.hkawzz.nkote.ui.telas

import com.hkawzz.nkote.ui.theme.Espaco
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AccountBox
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.hkawzz.nkote.ui.novidades.doApp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.hkawzz.nkote.BuildConfig
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.ui.Rotas
import com.hkawzz.nkote.ui.componentes.NkEstadoVazio
import com.hkawzz.nkote.ui.componentes.Subtela
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.NkDivisor
import com.hkawzz.nkote.ui.componentes.NkIconeRedondo
import com.hkawzz.nkote.ui.componentes.NkListItem
import com.hkawzz.nkote.ui.componentes.NkTituloTela
import com.hkawzz.nkote.ui.theme.EstiloValor

// Telas simples: A pagar e Objetivos (chegam em versões futuras), Mais, Sobre e o aviso "em breve".

private data class ItemMais(val rota: String, val titulo: String, val icone: ImageVector)

private val itensMais = listOf(
    ItemMais(Rotas.CONTAS, "Contas e carteiras", Icons.Rounded.AccountBox),
    ItemMais(Rotas.ANALISES, "Análises", com.hkawzz.nkote.ui.icones.IconesNk.de("crescimento")),
    ItemMais(Rotas.EMPRESTIMOS, "Empréstimos", com.hkawzz.nkote.ui.icones.IconesNk.de("dinheiro")),
    ItemMais(Rotas.CARTOES, "Cartões e crediários", com.hkawzz.nkote.ui.icones.IconesNk.de("cartao")),
    ItemMais(Rotas.CONTAS_FIXAS, "Contas fixas", Icons.Rounded.Refresh),
    ItemMais(Rotas.CATEGORIAS, "Categorias", Icons.Rounded.ShoppingCart),
    ItemMais(Rotas.BACKUP, "Backup e restauração", Icons.Rounded.Lock),
    // v0.13 (item 8): os rascunhos (desenhar, escrever e fazer contas com os números do app).
    ItemMais(Rotas.RASCUNHOS, "Rascunhos", com.hkawzz.nkote.ui.rascunhos.IconesDosRascunhos.caneta),
    // v0.13 (item 5): o modo simulação.
    ItemMais(Rotas.SIMULACAO, "Simular", Icons.Rounded.PlayArrow),
    ItemMais(Rotas.REGISTRO, "Registro de alterações", Icons.Rounded.Edit),
    ItemMais(Rotas.SOBRE, "Sobre", Icons.Rounded.Info),
) + com.hkawzz.nkote.versao.RecursosDaVersao.itensMais.map { (rota, titulo) ->
    // v0.9 (item 10): "Notificações dos bancos", só na versão pessoal.
    ItemMais(rota, titulo, Icons.Rounded.Notifications)
}

@Composable
fun MaisTela(aoAbrir: (String) -> Unit) {
    // v0.13: com Rascunhos e Simular, a lista passa da altura de um celular pequeno: rola.
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState())) {
        NkTituloTela("Mais")
        NkCard {
            itensMais.forEachIndexed { indice, item ->
                if (indice > 0) NkDivisor()
                NkListItem(
                    titulo = item.titulo,
                    inicio = { NkIconeRedondo(item.icone) },
                    fim = {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    aoClicar = { aoAbrir(item.rota) },
                )
            }
        }
    }
}

@Composable
fun EmBreveSubtela(titulo: String, aoVoltar: () -> Unit) {
    Subtela(titulo = titulo, aoVoltar = aoVoltar) { modifier ->
        NkEstadoVazio(
            icone = Icons.Rounded.Build,
            titulo = "Chega na v0.1.0",
            texto = "Esta tela está sendo construída.",
            modifier = modifier,
        )
    }
}

@Composable
fun SobreTela(aoVoltar: () -> Unit) {
    Subtela(titulo = "Sobre", aoVoltar = aoVoltar) { modifier ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(Espaco.s),
        ) {
            // v0.8.1: a assinatura do logo (versão para fundo escuro) no lugar do título.
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.hkawzz.nkote.R.drawable.nkote_assinatura),
                contentDescription = "NKote",
                modifier = Modifier.height(64.dp),
            )
            Text(
                "Versão ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                // v0.13 (item 11): a versão do GitHub usa a internet só para procurar e baixar a versão nova.
                com.hkawzz.nkote.versao.AtualizacaoDaVersao.TEXTO_DA_INTERNET ?: ("Finanças pessoais, 100% offline. Seus dados ficam só neste aparelho: " +
                    "o app não usa internet, não tem login e não envia nada para lugar nenhum."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val context = androidx.compose.ui.platform.LocalContext.current
            // v0.13 (item 10, ADR 0055): a folha de Novidades da versão instalada.
            val novidades = androidx.compose.runtime.remember { com.hkawzz.nkote.novidades.LeitorDeNovidades.doApp(context, BuildConfig.FLAVOR) }
            var verNovidades by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            if (novidades != null) {
                androidx.compose.material3.OutlinedButton(onClick = { verNovidades = true }) { Text("Novidades desta versão") }
                if (verNovidades) com.hkawzz.nkote.ui.novidades.NovidadesFolha(novidades) { verNovidades = false }
            }
            // v0.13 (item 11, ADR 0041): "Atualizações" nas versões pessoal e do GitHub (a da Play não tem).
            com.hkawzz.nkote.versao.AtualizacaoDaVersao.Secao()
            Text("Política de privacidade", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Espaco.s))
            if (Contato.POLITICA_DE_PRIVACIDADE.isBlank()) {
                Text(Contato.TEXTO_PROVISORIO_PRIVACIDADE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    Contato.POLITICA_DE_PRIVACIDADE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Contato.POLITICA_DE_PRIVACIDADE))) }
                    },
                )
            }
            Text("Suporte", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Espaco.s))
            Text(
                Contato.EMAIL_DE_SUPORTE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable {
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:${Contato.EMAIL_DE_SUPORTE}"))) }
                },
            )
        }
    }
}

/** v0.8 (G, ADR 0030): contatos mostrados em Mais → Sobre. Troque o link aqui quando ele existir. */
object Contato {
    /** Endereço da política de privacidade. Vazio = mostra [TEXTO_PROVISORIO_PRIVACIDADE]. */
    const val POLITICA_DE_PRIVACIDADE = ""
    const val TEXTO_PROVISORIO_PRIVACIDADE =
        "O link da política de privacidade chega antes da publicação na Play. Em resumo: o NKote não coleta, não envia e não compartilha nenhum dado."
    const val EMAIL_DE_SUPORTE = "hkawzzsuporte@gmail.com"
}
