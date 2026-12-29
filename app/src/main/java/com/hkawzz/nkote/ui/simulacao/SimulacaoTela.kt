package com.hkawzz.nkote.ui.simulacao

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.hkawzz.nkote.dados.CartaoNaSimulacao
import com.hkawzz.nkote.dados.FeitoNaSimulacao
import com.hkawzz.nkote.dados.FichaDaSimulacao
import com.hkawzz.nkote.dados.ItemDaSimulacao
import com.hkawzz.nkote.dados.NumerosDaSimulacao
import com.hkawzz.nkote.dados.ResumoDaSimulacao
import com.hkawzz.nkote.dados.descreverRegistro
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalSimulacoes
import com.hkawzz.nkote.ui.LocalSimulando
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkBotaoSecundario
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.componentes.Subtela
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.RosaDespesa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


/**
 * v0.13 (item 5, ADR 0050): Mais → Simular. Sem simulação aberta: começar (dos números de agora ou
 * do último backup). Com ela aberta: encerrar, com o antes e depois e "Salvar no app", "Descartar"
 * e "Voltar à simulação". Salvar com conflito pergunta item por item.
 */
@Composable
fun SimulacaoTela(aoVoltar: () -> Unit) {
    val simulacoes = LocalSimulacoes.current
    val simulando = LocalSimulando.current
    val context = LocalContext.current
    val escopo = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf(false) }
    var mensagem by remember { mutableStateOf<String?>(null) }
    var resumo by remember { mutableStateOf<ResumoDaSimulacao?>(null) }
    var conflitos by remember { mutableStateOf<List<ItemDaSimulacao>?>(null) }
    val ficarComOApp = remember { mutableStateMapOf<String, Boolean>() }
    var confirmarDescartar by remember { mutableStateOf(false) }

    fun rodar(acao: suspend () -> Unit) {
        if (ocupado) return // o segundo toque seguido não faz nada
        ocupado = true; mensagem = null
        escopo.launch {
            runCatching { acao() }.onFailure { mensagem = "Não foi possível: ${it.message ?: it.javaClass.simpleName}" }
            ocupado = false
        }
    }

    val escolherBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && simulacoes != null) rodar {
            val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } } ?: error("Não foi possível abrir o arquivo.")
            withContext(Dispatchers.IO) { simulacoes.comecar(FichaDaSimulacao.ORIGEM_BACKUP, bytes, uri.lastPathSegment) }
        }
    }

    LaunchedEffect(simulando) {
        if (simulando && simulacoes != null) {
            resumo = withContext(Dispatchers.IO) {
                runCatching { simulacoes.resumo() }.onFailure { mensagem = "Não foi possível ler as mudanças da simulação: ${it.message ?: it.javaClass.simpleName}" }.getOrNull()
            }
        }
    }

    Subtela(if (simulando) "Encerrar a simulação" else "Simular", aoVoltar) { modifier ->
        Column(modifier.verticalScroll(rememberScrollState()).padding(Espaco.l), verticalArrangement = Arrangement.spacedBy(Espaco.m)) {
            if (simulacoes == null) {
                Text("O modo simulação não está disponível aqui.")
                return@Column
            }
            if (!simulando) {
                Text(
                    "Teste à vontade: lance, exclua, prepare o mês. Nada disso toca os seus dados até você decidir. Enquanto a simulação estiver aberta, a sincronização com o PC e o backup automático ficam pausados, e as notificações dos bancos continuam chegando ao app de verdade. Fechar o app não encerra a simulação.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                NkBotaoPrimario("Simular a partir dos números de agora", {
                    rodar { withContext(Dispatchers.IO) { simulacoes.comecar(FichaDaSimulacao.ORIGEM_AGORA, simulacoes.backupDeAgora()) } }
                }, habilitado = !ocupado)
                NkBotaoSecundario("Simular a partir do último backup", {
                    rodar {
                        val ultimo = withContext(Dispatchers.IO) { ultimoBackupAutomatico(context) }
                        if (ultimo == null) {
                            mensagem = "Nenhum backup automático encontrado. Escolha um arquivo de backup."
                            escolherBackup.launch(arrayOf("*/*"))
                        } else {
                            withContext(Dispatchers.IO) { simulacoes.comecar(FichaDaSimulacao.ORIGEM_BACKUP, ultimo.second, ultimo.first) }
                        }
                    }
                }, habilitado = !ocupado)
            } else {
                val f = simulacoes.ficha
                Text(
                    when (f?.origem) {
                        FichaDaSimulacao.ORIGEM_BACKUP -> "Simulação a partir do backup ${f.backup.orEmpty()}."
                        else -> "Simulação a partir dos números de quando ela começou."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                resumo?.let { x ->
                    val m = x.itens
                    QuadroAntesDepois(x.antes, x.depois)
                    if (x.feitos.isNotEmpty()) QuadroDoQueFoiFeito(x.feitos)
                    if (x.cartoes.isNotEmpty()) QuadroDosCartoes(x.cartoes)
                    Text(
                        if (m.isEmpty()) "Nenhuma mudança feita na simulação." else "${m.size} registro(s) mexido(s) na simulação" + (m.count { it.conflito }.takeIf { it > 0 }?.let { ", $it também mudou no app depois" } ?: "") + ".",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val c = conflitos
                if (c == null) {
                    NkBotaoPrimario("Salvar no app", {
                        rodar {
                            val itens = withContext(Dispatchers.IO) { simulacoes.itens() }
                            val emConflito = itens.filter { it.conflito }
                            if (emConflito.isEmpty()) {
                                mensagem = withContext(Dispatchers.IO) { simulacoes.salvar(emptySet()) }
                            } else {
                                emConflito.forEach { ficarComOApp[it.chave] = true }
                                conflitos = emConflito
                            }
                        }
                    }, habilitado = !ocupado && resumo?.itens?.isNotEmpty() == true)
                    NkBotaoSecundario("Descartar", { confirmarDescartar = true }, habilitado = !ocupado)
                    NkBotaoSecundario("Voltar à simulação", aoVoltar, habilitado = !ocupado)
                } else {
                    Text("Estes registros mudaram também no app depois que a simulação começou. Escolha qual fica, um por um.", style = MaterialTheme.typography.bodyMedium)
                    for (item in c) {
                        NkCard {
                            Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
                                Text(item.resumo, style = MaterialTheme.typography.titleSmall)
                                OpcaoDoItem("Manter o do app: ${descreverRegistro(item.noApp)}", ficarComOApp[item.chave] == true) { ficarComOApp[item.chave] = true }
                                OpcaoDoItem("Usar o da simulação: ${descreverRegistro(item.naSimulacao)}", ficarComOApp[item.chave] == false) { ficarComOApp[item.chave] = false }
                            }
                        }
                    }
                    NkBotaoPrimario("Salvar no app", {
                        rodar { mensagem = withContext(Dispatchers.IO) { simulacoes.salvar(ficarComOApp.filterValues { it }.keys) } }
                    }, habilitado = !ocupado)
                    NkBotaoSecundario("Voltar", { conflitos = null }, habilitado = !ocupado)
                }
            }
            Text(
                "Ao salvar, o app guarda antes uma cópia completa (antes-da-simulacao-<data>.nkote) e leva para os seus dados só o que você mudou na simulação.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mensagem?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (confirmarDescartar) {
        AlertDialog(
            onDismissRequest = { confirmarDescartar = false },
            title = { Text("Descartar a simulação?") },
            text = { Text("Nada do que foi feito nela vai para os seus dados. Ela fica guardada em simulacoes/descartadas (as 3 últimas).") },
            confirmButton = {
                TextButton({
                    confirmarDescartar = false
                    rodar { withContext(Dispatchers.IO) { simulacoes?.descartar() } }
                }) { Text("Descartar", color = RosaDespesa) }
            },
            dismissButton = { TextButton({ confirmarDescartar = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun QuadroAntesDepois(antes: NumerosDaSimulacao, depois: NumerosDaSimulacao) {
    NkCard {
        Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            Row(Modifier.fillMaxWidth()) {
                Text("", Modifier.weight(1.2f))
                Text("No app", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text("Na simulação", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            }
            LinhaAntesDepois("Disponível", Dinheiro.formatar(antes.disponivel), Dinheiro.formatar(depois.disponivel))
            LinhaAntesDepois("Saldo total", Dinheiro.formatar(antes.saldoTotal), Dinheiro.formatar(depois.saldoTotal))
            LinhaAntesDepois("Movimentações", "${antes.movimentacoes}", "${depois.movimentacoes}")
        }
    }
}

/** v1.0.0 (item 7): o que foi feito, com o valor e a data. */
@Composable
private fun QuadroDoQueFoiFeito(feitos: List<FeitoNaSimulacao>) {
    NkCard {
        Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            Text("O que você fez (${feitos.size})", style = MaterialTheme.typography.labelLarge)
            for (f in feitos) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = Espaco.s)) {
                    Text(f.texto, style = MaterialTheme.typography.bodyMedium)
                    Text(Formatos.data(f.data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                f.valor?.let { Text(Dinheiro.formatar(it), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** v1.0.0 (item 7): o "Falta pagar" dos cartões e crediários mexidos, no app e na simulação. */
@Composable
private fun QuadroDosCartoes(cartoes: List<CartaoNaSimulacao>) {
    NkCard {
        Column(Modifier.padding(Espaco.m), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            Row(Modifier.fillMaxWidth()) {
                Text("Falta pagar", Modifier.weight(1.2f), style = MaterialTheme.typography.labelLarge)
                Text("No app", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text("Na simulação", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            }
            for (c in cartoes) LinhaAntesDepois(c.nome, c.faltaNoApp?.let(Dinheiro::formatar) ?: "não existe", c.faltaNaSimulacao?.let(Dinheiro::formatar) ?: "não existe")
        }
    }
}

@Composable
private fun LinhaAntesDepois(rotulo: String, antes: String, depois: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(rotulo, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(antes, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(depois, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = if (antes != depois) FontWeight.SemiBold else null)
    }
}

@Composable
private fun OpcaoDoItem(texto: String, marcada: Boolean, aoMarcar: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = marcada, onClick = aoMarcar)
        Text(texto, style = MaterialTheme.typography.bodySmall)
    }
}

/** O backup automático mais novo (nome e bytes), ou null se não há pasta ou nenhum arquivo. */
private suspend fun ultimoBackupAutomatico(context: android.content.Context): Pair<String, ByteArray>? {
    val app = context.applicationContext as? com.hkawzz.nkote.NkPayAplicacao ?: return null
    val uri = app.container.backupAutomatico.atual().pastaUri ?: return null
    val pasta = com.hkawzz.nkote.backup.PastaDoSeletor(context, uri)
    val ultimo = pasta.listar().filter { it.nome.startsWith(com.hkawzz.nkote.dados.BackupAutomaticoServico.PREFIXO) && it.nome.endsWith(com.hkawzz.nkote.dados.BackupServico.EXTENSAO) }
        .maxByOrNull { it.nome } ?: return null
    return ultimo.nome to pasta.ler(ultimo)
}
