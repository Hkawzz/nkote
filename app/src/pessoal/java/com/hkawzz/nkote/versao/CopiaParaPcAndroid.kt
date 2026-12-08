package com.hkawzz.nkote.versao

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hkawzz.nkote.NkPayAplicacao
import com.hkawzz.nkote.backup.PastaDoSeletor
import com.hkawzz.nkote.dados.CopiaParaPcServico
import com.hkawzz.nkote.dados.RegistroDaCopiaParaPc
import com.hkawzz.nkote.dados.ResultadoCopiaParaPc
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkBotaoSecundario
import com.hkawzz.nkote.ui.componentes.NkCabecalhoSecao
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.RosaDespesa
import com.hkawzz.nkote.ui.theme.VerdeEntrada
import kotlinx.coroutines.launch

// v0.10 (etapa B do PC, ADR 0040), só na versão pessoal: o celular deixa uma cópia fresca
// (nkote-pc-….nkote) para o app de PC, numa subpasta NKote-PC da pasta escolhida, quando o app
// vai para segundo plano e houve alteração. A regra está em CopiaParaPcServico (:nucleo).

/** Configuração e último resultado nas preferências do app (não é dado financeiro nem vai no backup). */
class RegistroDaCopiaNasPreferencias(context: Context) : RegistroDaCopiaParaPc {
    private val p = context.getSharedPreferences("copia-para-pc", Context.MODE_PRIVATE)
    override var ligada: Boolean get() = p.getBoolean("ligada", false); set(v) { p.edit().putBoolean("ligada", v).apply() }
    override var pastaUri: String? get() = p.getString("pasta", null); set(v) { p.edit().putString("pasta", v).apply() }
    override var marca: String? get() = p.getString("marca", null); set(v) { p.edit().putString("marca", v).apply() }
    override var ultimaEm: Long? get() = p.getLong("ultimaEm", 0).takeIf { it > 0 }; set(v) { p.edit().putLong("ultimaEm", v ?: 0).apply() }
    override var ultimoOk: Boolean? get() = if (p.contains("ok")) p.getBoolean("ok", false) else null; set(v) { if (v == null) p.edit().remove("ok").apply() else p.edit().putBoolean("ok", v).apply() }
    override var ultimaMensagem: String? get() = p.getString("mensagem", null); set(v) { p.edit().putString("mensagem", v).apply() }
}

object CopiaParaPc {
    fun registro(context: Context) = RegistroDaCopiaNasPreferencias(context.applicationContext)

    fun servico(app: NkPayAplicacao) = CopiaParaPcServico(app.container.banco, app.container.relogio, app.container.backup, registro(app))

    /** A subpasta NKote-PC dentro da pasta escolhida (criada na primeira vez). */
    fun pasta(context: Context): PastaDoSeletor? =
        registro(context).pastaUri?.let { PastaDoSeletor(context.applicationContext, it).subpasta(CopiaParaPcServico.SUBPASTA) }

    /** Uma vez só, sem exigir rede: o Drive do celular envia quando puder. */
    fun agendar(context: Context) {
        val pedido = OneTimeWorkRequestBuilder<CopiaParaPcWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork("copia-para-pc", ExistingWorkPolicy.REPLACE, pedido)
    }

    /** Ao ir para segundo plano (ON_STOP do processo), se a função estiver ligada. */
    fun observarSegundoPlano(app: android.app.Application) {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { if (registro(app).ligada) agendar(app) }
        })
    }
}

class CopiaParaPcWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? NkPayAplicacao ?: return Result.success()
        val pasta = runCatching { CopiaParaPc.pasta(app) }.getOrNull()
        CopiaParaPc.servico(app).executar(pasta)
        // Falhas ficam registradas; a tarefa termina como sucesso para não ser repetida sem fim.
        return Result.success()
    }
}

/** Mais → Backup → "Computador" (só na versão pessoal). */
@Composable
fun SecaoComputadorPessoal() {
    val context = LocalContext.current
    val container = LocalContainer.current
    val escopo = rememberCoroutineScope()
    val registro = remember { CopiaParaPc.registro(context) }
    var versao by remember { mutableIntStateOf(0) }
    var rodando by remember { mutableStateOf(false) }
    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            registro.pastaUri = uri.toString(); versao++
        }
    }
    // Lê "versao" para a seção se redesenhar quando a configuração muda (ela fica nas preferências).
    if (versao < 0) return
    NkCabecalhoSecao("Computador")
    NkCard {
        Column(Modifier.padding(Espaco.l), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            Text(
                "Deixa uma cópia dos seus dados numa subpasta NKote-PC, para o NKote do computador mostrar. Ela é feita quando você sai do app e mudou alguma coisa. Ficam só as 3 mais recentes; nenhum outro arquivo é apagado.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Deixar uma cópia para o PC", modifier = Modifier.weight(1f))
                Switch(checked = registro.ligada, onCheckedChange = { registro.ligada = it; versao++ })
            }
            // Sugestão: a mesma pasta do backup automático.
            val sugerida by androidx.compose.runtime.produceState<String?>(null) { value = container.backupAutomatico.atual().pastaUri }
            if (registro.pastaUri == null && sugerida != null) {
                NkBotaoSecundario("Usar a pasta do backup automático", { registro.pastaUri = sugerida; versao++ })
            }
            Text(if (registro.pastaUri == null) "Nenhuma pasta escolhida." else "Pasta escolhida (a cópia vai para NKote-PC dentro dela).", style = MaterialTheme.typography.bodyMedium)
            NkBotaoSecundario(if (registro.pastaUri == null) "Escolher pasta" else "Trocar pasta", { escolher.launch(null) })
            Text(
                when (registro.ultimoOk) {
                    null -> "Ainda não fez nenhuma cópia."
                    true -> "Última cópia para o PC: ${registro.ultimaEm?.let { Formatos.dataHora(it) }}"
                    false -> "Última tentativa falhou: ${registro.ultimaMensagem.orEmpty()}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = when (registro.ultimoOk) { true -> VerdeEntrada; false -> RosaDespesa; null -> MaterialTheme.colorScheme.onSurfaceVariant },
            )
            NkBotaoPrimario("Fazer agora", {
                rodando = true
                escopo.launch {
                    val app = context.applicationContext as NkPayAplicacao
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val pasta = runCatching { CopiaParaPc.pasta(app) }.getOrNull()
                        CopiaParaPc.servico(app).executar(pasta, forcar = true).let {
                            if (it == ResultadoCopiaParaPc.FALHOU && pasta == null && registro.pastaUri != null) registro.ultimaMensagem = "Não foi possível abrir a pasta escolhida."
                        }
                    }
                    rodando = false; versao++
                }
            }, habilitado = !rodando && registro.pastaUri != null)
        }
    }
}
