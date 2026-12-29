package com.hkawzz.nkote.versao

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hkawzz.nkote.dados.AoLigar
import com.hkawzz.nkote.dados.MotivoDaBase
import com.hkawzz.nkote.dados.ResumoDosDados
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.componentes.EstiloCard
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkBotaoSecundario
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.RosaDespesa
import com.hkawzz.nkote.ui.theme.VerdeEntrada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// v0.13 (itens 2 e 4, ADRs 0047 e 0049), só na versão pessoal: o selo da Início, a faixa da base
// nova e a tela de conflito ao ligar.

private val AmareloSelo = Color(0xFFFACC15)

private fun corDo(t: Selo.Tipo, neutra: Color) = when (t) {
    Selo.Tipo.OK -> VerdeEntrada
    Selo.Tipo.ENVIADO -> neutra
    Selo.Tipo.ATENCAO -> AmareloSelo
    Selo.Tipo.ERRO -> RosaDespesa
}

/** O selo e o botão de atualizar, ao lado do título da Início. Some com a sincronização desligada. */
@Composable
fun SeloNaInicio() {
    val context = LocalContext.current
    val container = LocalContainer.current
    val escopo = rememberCoroutineScope()
    val estado by container.banco.estadoDaSincronizacaoDao().observar().collectAsState(initial = null)
    var rodando by remember { mutableStateOf(false) }
    var aberto by remember { mutableStateOf(false) }
    // As presenças mudam junto com o estado (cada sincronização regrava os dois).
    val presencas by produceState(emptyList(), estado) { value = withContext(Dispatchers.IO) { SincronizacaoPessoal.presencas(context).ler() } }
    val e = estado ?: return
    // v1.0.0 (item 9): "Buscando…" enquanto espera a pasta, seja qual for o caminho (ao voltar, o minuto, o botão).
    val esperando by SincronizacaoPessoal.buscando.collectAsState()
    var buscando by remember { mutableStateOf(false) }
    LaunchedEffect(esperando > 0) {
        if (esperando > 0) delay(ESPERA_DO_BUSCANDO_MS)
        buscando = esperando > 0
    }
    val selo = if (buscando) SELO_BUSCANDO else seloDaSincronizacao(e, presencas, System.currentTimeMillis()) ?: return
    val neutra = MaterialTheme.colorScheme.onSurfaceVariant
    val cor = corDo(selo.tipo, neutra)

    Row(Modifier.padding(horizontal = Espaco.l), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = { aberto = true },
            shape = CircleShape,
            color = cor.copy(alpha = 0.14f),
            modifier = Modifier.semantics { contentDescription = "Sincronização: ${selo.texto}" },
        ) {
            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    when (selo.tipo) { Selo.Tipo.OK -> Icons.Rounded.CheckCircle; Selo.Tipo.ENVIADO -> Icons.Rounded.Info; else -> Icons.Rounded.Warning },
                    contentDescription = null, tint = cor, modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(selo.texto, style = MaterialTheme.typography.labelMedium, color = if (selo.tipo == Selo.Tipo.ENVIADO) neutra else cor, maxLines = 1)
            }
        }
        IconButton(
            onClick = {
                rodando = true
                escopo.launch {
                    withContext(Dispatchers.IO) { runCatching { SincronizacaoPessoal.sincronizarAgora(context, container) } }
                    rodando = false
                }
            },
            enabled = !rodando && !buscando,
        ) {
            if (rodando || buscando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Rounded.Refresh, contentDescription = "Sincronizar agora")
        }
    }
    if (aberto) {
        AlertDialog(
            onDismissRequest = { aberto = false },
            title = { Text(selo.texto) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
                    selo.detalhe?.let { Text(it) }
                    e.ultimaSincronizacaoEm?.let { Text("Última sincronização sem erro: ${Formatos.dataHora(it)}.", style = MaterialTheme.typography.bodySmall) }
                    presencaDoPc(presencas, e)?.let { Text("O PC apareceu na pasta pela última vez em ${Formatos.dataHora(it.ultimoContato)}.", style = MaterialTheme.typography.bodySmall) }
                    Text("Os detalhes ficam em Mais → Backup → Sincronizar com o PC.", style = MaterialTheme.typography.bodySmall, color = neutra)
                }
            },
            confirmButton = { TextButton({ aberto = false }) { Text("Fechar") } },
        )
    }
}

/**
 * A faixa "o outro aparelho começou de novo" (ADR 0047). Os dados daqui só mudam quando o dono
 * confirma; antes, o app guarda a cópia completa. Também dá para desligar a sincronização.
 */
@Composable
fun FaixaDaBaseNova() {
    val context = LocalContext.current
    val container = LocalContainer.current
    val escopo = rememberCoroutineScope()
    val info by SincronizacaoPessoal.baseNova.collectAsState()
    var confirmar by remember { mutableStateOf(false) }
    var rodando by remember { mutableStateOf(false) }
    var mensagem by remember { mutableStateOf<String?>(null) }
    val base = info ?: return
    val quem = if (base.dispositivoId.startsWith("pc")) "O PC" else "O outro aparelho"
    val (titulo, texto, botao) = when (base.motivo) {
        MotivoDaBase.ZERO -> Triple(
            "$quem começou do zero",
            "Os dados deste celular continuam aqui até você confirmar. Ao confirmar, o app guarda uma cópia completa deles e começa do zero também.",
            "Começar do zero aqui também",
        )
        MotivoDaBase.ESCOLHA -> Triple(
            "$quem ficou com os dados dele",
            "Os dados deste celular continuam aqui até você confirmar. Ao confirmar, o app guarda uma cópia completa deles e passa a usar os do outro aparelho.",
            "Usar os dados do outro aparelho",
        )
        else -> Triple(
            "$quem ligou a sincronização de novo",
            "Os dados deste celular continuam aqui até você confirmar. Ao confirmar, o app guarda uma cópia completa deles e passa a usar os da pasta.",
            "Usar os dados da pasta",
        )
    }
    NkCard(estilo = EstiloCard.ELEVADO) {
        Column(Modifier.padding(Espaco.l), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall, color = AmareloSelo)
            Text(texto, style = MaterialTheme.typography.bodySmall)
            NkBotaoPrimario(botao, { confirmar = true }, habilitado = !rodando)
            NkBotaoSecundario("Desligar a sincronização", {
                rodando = true
                escopo.launch { SincronizacaoPessoal.desligar(context, container); rodando = false }
            }, habilitado = !rodando)
            mensagem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = RosaDespesa) }
        }
    }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text(botao + "?") },
            text = { Text("Antes, o app guarda uma cópia completa dos dados deste celular (antes-da-escolha-<data>.nkote, na pasta do backup automático) e uma cópia do banco. Nada é apagado na pasta.") },
            confirmButton = {
                TextButton({
                    confirmar = false
                    rodando = true; mensagem = null
                    escopo.launch {
                        mensagem = runCatching {
                            withContext(Dispatchers.IO) {
                                val s = SincronizacaoPessoal.sincronizador(context, container) ?: error("Escolha a pasta de novo.")
                                LigarNoCelular(context, container, s, SincronizacaoPessoal.pasta(context, container)!!).aceitarBaseNova()
                            }
                            SincronizacaoPessoal.baseNova.value = null
                            null
                        }.getOrElse { "Não foi possível: ${it.message ?: it.javaClass.simpleName}" }
                        rodando = false
                    }
                }) { Text("Confirmar") }
            },
            dismissButton = { TextButton({ confirmar = false }) { Text("Cancelar") } },
        )
    }
}

/** "Os dois têm dados diferentes": os dois quadros e as três escolhas (não existe "juntar"). */
@Composable
fun DialogoDeConflito(
    c: AoLigar.Conflito,
    ocupado: Boolean,
    aoFicarComCelular: () -> Unit,
    aoFicarComPc: () -> Unit,
    aoComecarDoZero: () -> Unit,
    aoCancelar: () -> Unit,
) {
    var confirmar by remember { mutableStateOf<String?>(null) }
    val doPc = c.daPasta.aparelho.startsWith("pc")
    Dialog(onDismissRequest = aoCancelar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth(0.94f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(Espaco.l), verticalArrangement = Arrangement.spacedBy(Espaco.s)) {
                Text("Os dois têm dados diferentes", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Este celular e a pasta da sincronização já têm dados, e eles não são os mesmos. Escolha com quais ficar. Não dá para juntar os dois.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                QuadroDoConflito("Este celular", c.daqui, "este celular")
                QuadroDoConflito(if (doPc) "Na pasta (PC)" else "Na pasta (outro aparelho)", c.daPasta, c.daPasta.aparelho)
                Text(
                    "Antes de qualquer escolha, o lado que perde os dados guarda uma cópia completa deles (antes-da-escolha-<data>.nkote). Neste celular ela fica na pasta do backup automático, com uma cópia do banco. Nada é apagado na pasta.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                NkBotaoPrimario(if (doPc) "Ficar com os do PC" else "Ficar com os da pasta", { confirmar = "pasta" }, habilitado = !ocupado)
                NkBotaoPrimario("Ficar com os do celular", aoFicarComCelular, habilitado = !ocupado)
                TextButton({ confirmar = "zero" }, enabled = !ocupado, modifier = Modifier.fillMaxWidth()) { Text("Começar do zero nos dois", color = RosaDespesa) }
                TextButton(aoCancelar, enabled = !ocupado, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
            }
        }
    }
    when (confirmar) {
        "pasta" -> AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("Trocar os dados deste celular?") },
            text = { Text("Os dados deste celular são trocados pelos da pasta. Antes, o app guarda uma cópia completa deles (antes-da-escolha-<data>.nkote) e uma cópia do banco.") },
            confirmButton = { TextButton({ confirmar = null; aoFicarComPc() }) { Text("Trocar") } },
            dismissButton = { TextButton({ confirmar = null }) { Text("Voltar") } },
        )
        "zero" -> AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("Começar do zero nos dois?") },
            text = { Text("Este celular guarda uma cópia completa dos dados dele, apaga os dados e publica uma base vazia. O outro aparelho só apaga os dele quando você confirmar lá, e guarda a cópia dele também.") },
            confirmButton = { TextButton({ confirmar = null; aoComecarDoZero() }) { Text("Começar do zero", color = RosaDespesa) } },
            dismissButton = { TextButton({ confirmar = null }) { Text("Voltar") } },
        )
    }
}

@Composable
private fun QuadroDoConflito(titulo: String, r: ResumoDosDados, aparelho: String) {
    NkCard {
        Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text("Última alteração: ${r.ultimaAlteracao?.let { Formatos.dataHora(it) } ?: "nenhuma"}", style = MaterialTheme.typography.bodyMedium)
            Text("Movimentações: ${r.movimentacoes}", style = MaterialTheme.typography.bodyMedium)
            Text("Saldo total: ${Dinheiro.formatar(r.saldoTotal)}", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(2.dp))
            Text("Aparelho: $aparelho", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
