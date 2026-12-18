package com.hkawzz.nkote.atualizador

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.Lilas
import com.hkawzz.nkote.ui.theme.RaioV2
import com.hkawzz.nkote.ui.theme.Superficies
import com.hkawzz.nkote.ui.theme.TextoSecundario
import kotlinx.coroutines.launch
import java.time.LocalDate

/** O que a pessoa escolheu sobre as atualizações (preferências do aparelho; não vai no backup). */
class PreferenciasDaAtualizacao(context: Context, private val automaticoPorPadrao: Boolean) {
    private val prefs = context.applicationContext.getSharedPreferences("atualizacao", Context.MODE_PRIVATE)
    var automatico: Boolean
        get() = prefs.getBoolean("automatico", automaticoPorPadrao)
        set(v) { prefs.edit().putBoolean("automatico", v).apply() }
    var ultimaProcura: Long
        get() = prefs.getLong("ultima_procura", -1)
        set(v) { prefs.edit().putLong("ultima_procura", v).apply() }
    /** A versão em que a pessoa tocou "Depois" na Início. */
    var dispensada: String?
        get() = prefs.getString("dispensada", null)
        set(v) { prefs.edit().putString("dispensada", v).apply() }

    /** Procura sozinho no máximo uma vez por dia, e só com o automático ligado. */
    fun deveProcurarHoje(hoje: LocalDate = LocalDate.now()): Boolean = automatico && ultimaProcura != hoje.toEpochDay()
}

private fun tamanho(bytes: Long?): String = bytes?.let { "%.1f MB".format(java.util.Locale.forLanguageTag("pt-BR"), it / 1_048_576.0) } ?: ""

/**
 * Mais → Sobre → "Atualizações". [comoFunciona]: uma frase sobre a fonte (internet ou pasta do Drive).
 * [antes]: o que vem antes do botão (ex.: escolher a pasta). [podeProcurar]: false enquanto falta algo.
 */
@Composable
fun SecaoDeAtualizacao(
    atualizador: Atualizador,
    prefs: PreferenciasDaAtualizacao,
    comoFunciona: String,
    textoDoAutomatico: String,
    podeProcurar: Boolean = true,
    antes: @Composable () -> Unit = {},
) {
    val estado by atualizador.estado.collectAsState()
    val resposta by Instalador.resultado.collectAsState()
    val escopo = rememberCoroutineScope()
    val context = LocalContext.current
    var automatico by remember { mutableStateOf(prefs.automatico) }
    Column(Modifier.fillMaxWidth().testTag("atualizacoes"), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
        Text("Atualizações", style = MaterialTheme.typography.titleSmall)
        Text(comoFunciona, style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
        antes()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(textoDoAutomatico, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(automatico, { automatico = it; prefs.automatico = it })
        }
        when (val e = estado) {
            EstadoDaAtualizacao.Parado -> {}
            EstadoDaAtualizacao.Procurando -> Text("Procurando…", style = MaterialTheme.typography.bodyMedium, color = TextoSecundario)
            is EstadoDaAtualizacao.EmDia -> Text("Você já tem a versão mais nova (${e.versao}).", style = MaterialTheme.typography.bodyMedium, color = TextoSecundario)
            is EstadoDaAtualizacao.Erro -> Text(e.mensagem, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            is EstadoDaAtualizacao.Disponivel -> {
                Text("Versão ${e.oferta.versao} disponível. ${tamanho(e.oferta.tamanho)}".trim(), style = MaterialTheme.typography.bodyMedium, color = Lilas)
                Text("Antes de atualizar, faça um backup (Mais → Backup).", style = MaterialTheme.typography.bodySmall, color = TextoSecundario)
                Button(onClick = { escopo.launch { atualizador.baixarEInstalar(e.oferta) } }) { Text("Baixar e atualizar") }
            }
            is EstadoDaAtualizacao.Baixando -> {
                Text("Baixando a versão ${e.oferta.versao}…", style = MaterialTheme.typography.bodyMedium)
                val total = e.total
                if (total != null && total > 0) LinearProgressIndicator(progress = { (e.copiados.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            is EstadoDaAtualizacao.FaltaPermissao -> {
                Text("Para atualizar por aqui, permita que o NKote instale apps (só é pedido uma vez).", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { runCatching { context.startActivity(Instalador.intentDaPermissao(context)) } }) { Text("Permitir") }
                TextButton(onClick = { escopo.launch { atualizador.baixarEInstalar(e.oferta) } }) { Text("Já permiti, continuar") }
            }
            is EstadoDaAtualizacao.Instalando -> Text(
                resposta ?: "Confirme a atualização na janela do Android. Seus dados continuam no celular.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (estado !is EstadoDaAtualizacao.Baixando && estado !is EstadoDaAtualizacao.Procurando) {
            OutlinedButton(onClick = { escopo.launch { atualizador.procurar(); prefs.ultimaProcura = LocalDate.now().toEpochDay() } }, enabled = podeProcurar) {
                Text("Procurar atualização")
            }
        }
    }
}

/**
 * A faixa na Início quando a procura automática (uma vez por dia) achou uma versão nova.
 * "Depois" esconde a faixa até sair outra versão.
 */
@Composable
fun AvisoDeAtualizacao(atualizador: Atualizador, prefs: PreferenciasDaAtualizacao, podeProcurar: () -> Boolean = { true }) {
    val estado by atualizador.estado.collectAsState()
    val escopo = rememberCoroutineScope()
    var dispensada by remember { mutableStateOf(prefs.dispensada) }
    LaunchedEffect(Unit) {
        if (prefs.deveProcurarHoje() && podeProcurar()) {
            prefs.ultimaProcura = LocalDate.now().toEpochDay()
            atualizador.procurar()
        }
    }
    val resposta by Instalador.resultado.collectAsState()
    val context = LocalContext.current
    val oferta = when (val e = estado) {
        is EstadoDaAtualizacao.Disponivel -> e.oferta
        is EstadoDaAtualizacao.Baixando -> e.oferta
        is EstadoDaAtualizacao.FaltaPermissao -> e.oferta
        is EstadoDaAtualizacao.Instalando -> e.oferta
        else -> null
    } ?: return
    if (oferta.versao == dispensada) return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Espaco.m, vertical = Espaco.xs).clip(RaioV2.formaCard)
            .background(Superficies.card).padding(horizontal = Espaco.m, vertical = Espaco.xs).testTag("aviso-atualizacao"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val texto = when (val e = estado) {
                is EstadoDaAtualizacao.Baixando -> "Baixando o NKote ${oferta.versao}…"
                is EstadoDaAtualizacao.FaltaPermissao -> "Permita que o NKote instale apps para atualizar."
                is EstadoDaAtualizacao.Instalando -> resposta ?: "Confirme a atualização na janela do Android."
                else -> "NKote ${oferta.versao} disponível"
            }
            Text(texto, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            when (val e = estado) {
                is EstadoDaAtualizacao.Disponivel -> {
                    TextButton(onClick = { prefs.dispensada = oferta.versao; dispensada = oferta.versao }) { Text("Depois", color = TextoSecundario) }
                    TextButton(onClick = { escopo.launch { atualizador.baixarEInstalar(e.oferta) } }) { Text("Atualizar") }
                }
                is EstadoDaAtualizacao.FaltaPermissao -> {
                    TextButton(onClick = { runCatching { context.startActivity(Instalador.intentDaPermissao(context)) } }) { Text("Permitir") }
                    TextButton(onClick = { escopo.launch { atualizador.baixarEInstalar(e.oferta) } }) { Text("Continuar") }
                }
                else -> {}
            }
        }
        (estado as? EstadoDaAtualizacao.Baixando)?.let { b ->
            val total = b.total
            if (total != null && total > 0) LinearProgressIndicator(progress = { (b.copiados.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(bottom = Espaco.xs))
            else LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = Espaco.xs))
        }
    }
}
