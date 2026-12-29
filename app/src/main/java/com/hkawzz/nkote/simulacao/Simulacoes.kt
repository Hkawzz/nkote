package com.hkawzz.nkote.simulacao

import android.content.Context
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.AplicadorDaSimulacao
import com.hkawzz.nkote.dados.BackupServico
import com.hkawzz.nkote.dados.FichaDaSimulacao
import com.hkawzz.nkote.dados.ItemDaSimulacao
import com.hkawzz.nkote.dados.NOME_DO_BANCO_DA_SIMULACAO
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.NumerosDaSimulacao
import com.hkawzz.nkote.dados.PastaDeBackup
import com.hkawzz.nkote.dados.RegistroDeBackupEmMemoria
import com.hkawzz.nkote.dados.ResumoDaSimulacao
import com.hkawzz.nkote.dados.Sincronizador
import com.hkawzz.nkote.dados.criarSimulacao
import com.hkawzz.nkote.dados.numerosDe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * v0.13 (item 5, ADR 0050): o modo simulação no celular. Os dados são copiados para `simulacao.db`
 * (um backup do app, ou o último backup, restaurado nele) e a interface passa a usar esse banco, com
 * a faixa "Simulação · nada aqui é real ainda". O app de verdade continua em [real]: as notificações
 * dos bancos vão para ele. A sincronização, o backup automático e as cópias ficam pausados enquanto
 * houver simulação aberta. Ela sobrevive a fechar o app (a ficha fica em `simulacao/simulacao.json`).
 */
class Simulacoes(
    private val app: Context,
    private val real: AppContainer,
    private val abrirBanco: () -> NkPayBanco = { NkPayBanco.criarSimulacao(app) },
    private val arquivoDoBanco: () -> File = { app.getDatabasePath(NOME_DO_BANCO_DA_SIMULACAO) },
    /** A pasta do backup automático (a cópia antes-da-simulacao vai ao lado dos automáticos). */
    private val pastaDoBackup: suspend () -> PastaDeBackup? = { real.backupAutomatico.atual().pastaUri?.let { com.hkawzz.nkote.backup.PastaDoSeletor(app, it) } },
) {
    private val pasta = File(app.filesDir, "simulacao")
    private val arquivoDaFicha = File(pasta, "simulacao.json")
    private val _atual = MutableStateFlow<AppContainer?>(null)
    /** O container da simulação aberta (null = o app de verdade). */
    val atual: StateFlow<AppContainer?> = _atual
    private var escopo: CoroutineScope? = null
    /** Um encerramento por vez. */
    private val umaVez = Mutex()
    @Volatile var ficha: FichaDaSimulacao? = null
        private set

    /** Há uma simulação aberta (lido do disco: vale também para as tarefas em segundo plano). */
    val ativa: Boolean get() = arquivoDaFicha.exists()

    /** Ao abrir o app: se a simulação ficou aberta, a interface volta para ela. */
    fun abrirSeExistir() {
        if (_atual.value != null || !arquivoDaFicha.exists()) return
        val f = runCatching { Sincronizador.json.decodeFromString(FichaDaSimulacao.serializer(), arquivoDaFicha.readText()) }.getOrNull() ?: return
        ficha = f
        _atual.value = container(abrirBanco())
    }

    private fun container(banco: NkPayBanco): AppContainer {
        val e = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { escopo = it }
        return AppContainer(banco, real.relogio, e, File(pasta, "copias"), RegistroDeBackupEmMemoria(), real.avisos)
    }

    /**
     * Começa uma simulação com os dados do arquivo [bytes] (um `.nkote`): o backup de agora do app
     * ([FichaDaSimulacao.ORIGEM_AGORA]) ou o último backup ([FichaDaSimulacao.ORIGEM_BACKUP]).
     */
    suspend fun comecar(origem: String, bytes: ByteArray, nomeDoBackup: String? = null) {
        check(!ativa) { "Já existe uma simulação aberta." }
        // Restos de um começo que não terminou (sem ficha) são do próprio app: saem antes.
        listOf("", "-wal", "-shm").forEach { File(arquivoDoBanco().path + it).delete() }
        pasta.mkdirs()
        val banco = abrirBanco()
        try {
            val servico = BackupServico(banco, real.relogio, "simulacao", File(pasta, "copias"), RegistroDeBackupEmMemoria())
            servico.restaurar(servico.ler(bytes.inputStream()))
            val f = FichaDaSimulacao(origem = origem, criadaEm = real.relogio.agora(), posicaoInicial = banco.sincronizacaoDao().ultimaPosicaoDaAuditoria(), backup = nomeDoBackup)
            val tmp = File(pasta, "simulacao.json.tmp")
            tmp.writeText(Sincronizador.json.encodeToString(FichaDaSimulacao.serializer(), f))
            check(tmp.renameTo(arquivoDaFicha)) { "Não foi possível gravar a ficha da simulação." }
            ficha = f
            _atual.value = container(banco)
        } catch (e: Exception) {
            banco.close()
            throw e
        }
    }

    /** O backup de agora do app de verdade (para "Simular a partir dos números de agora"). */
    suspend fun backupDeAgora(): ByteArray = ByteArrayOutputStream().also { real.backup.exportar(it, marcarComoUltimo = false) }.toByteArray()

    /** v1.0.0 (item 7): antes e depois, o que foi feito e os cartões mexidos. */
    suspend fun resumo(): ResumoDaSimulacao = aplicador().let { (a, f) -> a.resumo(f) }

    /** Antes e depois: os números do app e os da simulação. */
    suspend fun numeros(): Pair<NumerosDaSimulacao, NumerosDaSimulacao> {
        val sim = _atual.value ?: error("Nenhuma simulação aberta.")
        return numerosDe(real.banco, real.relogio) to numerosDe(sim.banco, real.relogio)
    }

    private fun aplicador(): Pair<AplicadorDaSimulacao, FichaDaSimulacao> {
        val sim = _atual.value ?: error("Nenhuma simulação aberta.")
        return AplicadorDaSimulacao(real.banco, sim.banco, real.relogio) to (ficha ?: error("A ficha da simulação sumiu."))
    }

    /** Cada registro mexido na simulação, com o conflito marcado. */
    suspend fun itens(): List<ItemDaSimulacao> = aplicador().let { (a, f) -> a.itens(f) }

    /**
     * "Salvar no app": guarda antes `antes-da-simulacao-<data>.nkote`, leva só as mudanças (menos as
     * de [ficarComOApp]) e encerra a simulação. Devolve o texto para o dono.
     */
    suspend fun salvar(ficarComOApp: Set<String>): String = umaVez.withLock {
        // v1.0.0: o segundo toque chega aqui com a simulação já encerrada: nada a fazer.
        if (_atual.value == null) return _aviso.value.orEmpty()
        val (a, f) = aplicador()
        val onde = guardarAntes()
        val gravados = a.aplicar(f, ficarComOApp)
        val texto = "Salvo: $gravados mudança(s) da simulação entraram no app. Antes, o app guardou $onde."
        _aviso.value = texto
        encerrar("aplicadas")
        return texto
    }

    /** "Descartar": nada vai para o app; a simulação fica em simulacoes/descartadas (as 3 últimas). */
    suspend fun descartar(): Unit = umaVez.withLock {
        if (_atual.value == null) return
        _aviso.value = "Simulação descartada. Nada foi para os seus dados; ela fica guardada em simulacoes/descartadas (as 3 últimas)."
        encerrar("descartadas")
    }

    private val _aviso = MutableStateFlow<String?>(null)
    /** O que aconteceu ao encerrar, para o app de verdade mostrar (a tela da simulação já fechou). */
    val aviso: StateFlow<String?> = _aviso
    fun avisoVisto() { _aviso.value = null }

    private suspend fun guardarAntes(): String {
        val nome = "antes-da-simulacao-${carimbo(real.relogio.agora())}${BackupServico.EXTENSAO}"
        val naPasta = runCatching { pastaDoBackup()?.criar(nome)?.use { real.backup.exportar(it, marcarComoUltimo = false) } }.getOrNull() != null
        if (naPasta) return "$nome na pasta do backup automático"
        val interna = File(app.filesDir, "antes-da-simulacao").apply { mkdirs() }
        File(interna, nome).outputStream().use { real.backup.exportar(it, marcarComoUltimo = false) }
        return "$nome na pasta interna do app"
    }

    /** Fecha o banco da simulação e o guarda em simulacoes/[destino]/<data>/ (ficam as 3 últimas). */
    private suspend fun encerrar(destino: String): Unit = withContext(NonCancellable + Dispatchers.IO) {
        // A tela que pediu (dentro da simulação) some assim que _atual vira null: o resto não pode
        // ser cancelado junto. As consultas vivas do container da simulação (stateIn) terminam antes
        // de o banco fechar; senão uma delas reabre o arquivo já movido (visto na CI).
        val c = _atual.value
        _atual.value = null
        escopo?.coroutineContext?.get(Job)?.cancelAndJoin(); escopo = null
        delay(300) // a interface larga as telas da simulação
        c?.banco?.close()
        val guarda = File(app.filesDir, "simulacoes/$destino").apply { mkdirs() }
        val alvo = File(guarda, carimbo(real.relogio.agora())).apply { mkdirs() }
        val banco = arquivoDoBanco()
        for (sufixo in listOf("", "-wal", "-shm")) {
            val a = File(banco.path + sufixo)
            if (a.exists() && !a.renameTo(File(alvo, a.name))) a.copyTo(File(alvo, a.name), overwrite = true).also { a.delete() }
        }
        if (arquivoDaFicha.exists()) arquivoDaFicha.renameTo(File(alvo, arquivoDaFicha.name))
        ficha = null
        guarda.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.name }?.drop(MANTER)?.forEach { it.deleteRecursively() }
        Unit
    }

    companion object {
        /** Quantas simulações encerradas ficam guardadas em cada pasta (descartadas e aplicadas). */
        const val MANTER = 3
        private val formato = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
        fun carimbo(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(formato)
    }
}
