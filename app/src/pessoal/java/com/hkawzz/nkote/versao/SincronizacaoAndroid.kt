package com.hkawzz.nkote.versao

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hkawzz.nkote.NkPayAplicacao
import com.hkawzz.nkote.dados.AoLigar
import com.hkawzz.nkote.dados.ArquivoDePresencas
import com.hkawzz.nkote.dados.MotivoDaBase
import com.hkawzz.nkote.dados.CopiasAntesDeSincronizar
import com.hkawzz.nkote.dados.InfoDaBase
import com.hkawzz.nkote.dados.PastaDeSincronizacao
import com.hkawzz.nkote.dados.mesmoNomeDePasta
import com.hkawzz.nkote.dados.Sincronizador
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.ui.Formatos
import com.hkawzz.nkote.ui.LocalContainer
import com.hkawzz.nkote.ui.componentes.NkBotaoPrimario
import com.hkawzz.nkote.ui.componentes.NkBotaoSecundario
import com.hkawzz.nkote.ui.componentes.NkCabecalhoSecao
import com.hkawzz.nkote.ui.componentes.NkCard
import com.hkawzz.nkote.ui.theme.Espaco
import com.hkawzz.nkote.ui.theme.RosaDespesa
import com.hkawzz.nkote.ui.theme.VerdeEntrada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// v0.11 (fase 2 do PC, ADR 0043), só na versão pessoal: sincronização com o NKote do PC por uma
// subpasta NKote-Sync da pasta escolhida (Google Drive). A regra está no Sincronizador (:nucleo).
// Substitui a cópia para o PC da v0.10: os nkote-pc-* que já existem ficam; nenhum novo é criado.

private val Amarelo = Color(0xFFFACC15)

/** Para desligar sem depender da pasta (ela pode ter sumido). */
private object PastaVazia : PastaDeSincronizacao {
    override suspend fun listar(caminho: String) = emptyList<String>()
    override suspend fun ler(caminho: String): ByteArray? = null
    override suspend fun gravar(caminho: String, bytes: ByteArray) = error("sem pasta")
}

/** A subpasta NKote-Sync dentro da árvore escolhida pelo seletor do Android. Caminhos com "/". */
class PastaDaSincronizacaoAndroid(
    context: Context,
    uriDaArvore: String,
    private val esperaMs: Long = 15_000,
) : PastaDeSincronizacao {
    private val cr = context.contentResolver
    private val arvore = Uri.parse(uriDaArvore)

    private data class Doc(val id: String, val nome: String, val pasta: Boolean)

    /**
     * v0.11.2: o app do Google Drive responde a uma listagem NA HORA com a lista que tem guardada e
     * marca o resultado com EXTRA_LOADING enquanto busca a nova; quando termina, avisa a URI do
     * resultado. Usar a resposta imediata deixava a sincronização "um atrás" (cada vez via o que a
     * vez anterior tinha pedido). Agora, se a resposta vier "carregando", espera o aviso (até
     * [esperaMs]) e pergunta de novo, no máximo [TENTATIVAS] vezes.
     */
    private fun <T> consultar(uri: Uri, colunas: Array<String>, ler: (Cursor) -> T): T? {
        var tentativa = 0
        while (true) {
            val aviso = CountDownLatch(1)
            val observador = object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) = aviso.countDown()
            }
            // Registrado ANTES da consulta, para não perder um aviso que chegue logo.
            cr.registerContentObserver(uri, true, observador)
            try {
                val c = cr.query(uri, colunas, null, null, null) ?: return null
                c.notificationUri?.let { avisosDaPasta[uri] = it }
                val carregando = c.extras?.getBoolean(DocumentsContract.EXTRA_LOADING, false) == true
                if (!carregando || tentativa >= TENTATIVAS) return c.use(ler)
                val alvo = c.notificationUri
                if (alvo != null && alvo != uri) cr.registerContentObserver(alvo, true, observador)
                c.close()
                aviso.await(esperaMs, TimeUnit.MILLISECONDS)
            } finally {
                cr.unregisterContentObserver(observador)
            }
            tentativa++
        }
    }

    /** O resultado de um pedido de lista nova: [aceito] null = o provedor lançou um erro ([erro]). */
    data class PedidoDeListaNova(val aceito: Boolean?, val avisou: Boolean, val erro: String? = null)

    /** A URI que o provedor avisa quando a lista de uma pasta muda (vem de cada listagem). */
    private val avisosDaPasta = ConcurrentHashMap<Uri, Uri>()
    /** As pastas que já receberam o pedido de lista nova nesta sincronização (um por pasta, não um por leitura). */
    private val pedidasNaRodada: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override suspend fun comecarRodada() = pedidasNaRodada.clear()

    /**
     * v0.11.3: o app do Google Drive responde à listagem com a lista que tem guardada e muitas vezes nem
     * marca EXTRA_LOADING: a lista nova só vinha quando alguém abria a pasta no app do Drive. Antes de
     * listar, pede ao provedor a lista nova com `ContentResolver.refresh` (o que o app Arquivos faz ao
     * puxar a tela para baixo). Se ele aceitar, espera o aviso de que terminou (até [esperaMs]). Se
     * recusar (false) ou lançar um erro, segue como antes. Nunca falha por causa disso.
     */
    fun pedirListaNova(id: String): PedidoDeListaNova {
        val filhosUri = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, id)
        val aviso = CountDownLatch(1)
        val observador = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) = aviso.countDown()
        }
        var erro: String? = null
        fun tentar(uri: Uri) = try {
            cr.refresh(uri, null, null)
        } catch (e: Exception) {
            erro = e.message ?: e.javaClass.simpleName
            false
        }
        return try {
            // Registrado ANTES do pedido, para não perder um aviso que chegue logo.
            listOfNotNull(filhosUri, docUri(id), avisosDaPasta[filhosUri]).distinct().forEach { cr.registerContentObserver(it, true, observador) }
            val aceito = tentar(docUri(id)) || tentar(filhosUri)
            when {
                aceito -> PedidoDeListaNova(true, avisou = aviso.await(esperaMs, TimeUnit.MILLISECONDS))
                erro != null -> PedidoDeListaNova(null, avisou = false, erro = erro)
                else -> PedidoDeListaNova(false, avisou = false)
            }
        } catch (e: Exception) {
            PedidoDeListaNova(null, avisou = false, erro = e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { cr.unregisterContentObserver(observador) }
        }
    }

    private fun filhos(paiId: String): List<Doc> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, paiId)
        val colunas = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        return consultar(uri, colunas) { c ->
            val l = mutableListOf<Doc>()
            while (c.moveToNext()) l += Doc(c.getString(0), c.getString(1) ?: "", c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)
            l
        }.orEmpty()
    }

    private fun docUri(id: String) = DocumentsContract.buildDocumentUriUsingTree(arvore, id)

    /**
     * v0.11.1: o Drive pode ter DUAS pastas com o mesmo nome (os dois aparelhos criaram "lotes" antes de
     * ele juntar). As subpastas de [paiId] que valem como [nome], a primeira criada antes.
     */
    private fun iguais(paiId: String, nome: String): List<Doc> =
        filhos(paiId).filter { it.pasta && mesmoNomeDePasta(it.nome, nome) }.sortedWith(compareBy({ it.nome != nome }, { it.id }))

    /** Os ids de TODAS as pastas do caminho (a partir de NKote-Sync). */
    private fun pastas(partes: List<String>): List<String> =
        (listOf(RAIZ) + partes).fold(listOf(DocumentsContract.getTreeDocumentId(arvore))) { atuais, p -> atuais.flatMap { iguais(it, p).map(Doc::id) } }

    /** A pasta onde gravar: uma que já existe em cada nível; só cria o que falta. */
    private fun pastaParaGravar(partes: List<String>): String =
        (listOf(RAIZ) + partes).fold(DocumentsContract.getTreeDocumentId(arvore)) { atual, nome ->
            iguais(atual, nome).firstOrNull()?.id
                ?: DocumentsContract.createDocument(cr, docUri(atual), DocumentsContract.Document.MIME_TYPE_DIR, nome)
                    ?.let { DocumentsContract.getDocumentId(it) } ?: error("a pasta não aceitou a subpasta $nome")
        }

    private fun partes(caminho: String) = caminho.split('/').filter { it.isNotEmpty() }

    override suspend fun listar(caminho: String): List<String> = withContext(Dispatchers.IO) {
        val ids = pastas(partes(caminho))
        // v0.11.3: só a pasta listada recebe o pedido (lotes e as dos aparelhos), uma vez por sincronização.
        // Gravar não pede nada: o envio não espera o Drive.
        ids.filter { pedidasNaRodada.add(it) }.forEach { pedirListaNova(it) }
        ids.flatMap { id -> filhos(id).map { it.nome } }.filterNot { it.endsWith(".tmp") }.distinct().sorted()
    }

    override suspend fun ler(caminho: String): ByteArray? = withContext(Dispatchers.IO) {
        val p = partes(caminho)
        val doc = pastas(p.dropLast(1)).firstNotNullOfOrNull { id -> filhos(id).firstOrNull { !it.pasta && it.nome == p.last() } }
            ?: return@withContext null
        cr.openInputStream(docUri(doc.id))?.use { it.readBytes() }
    }

    override suspend fun gravar(caminho: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val p = partes(caminho)
        val nome = p.last()
        val candidatas = pastas(p.dropLast(1))
        val paiId = candidatas.firstOrNull { id -> filhos(id).any { !it.pasta && it.nome == nome } } ?: candidatas.firstOrNull() ?: pastaParaGravar(p.dropLast(1))
        val existente = filhos(paiId).firstOrNull { !it.pasta && it.nome == nome }
        if (existente != null) {
            // Só acontece ao regravar o MESMO lote pendente (conteúdo idêntico).
            cr.openOutputStream(docUri(existente.id), "wt")?.use { it.write(bytes) } ?: error("não foi possível regravar $nome")
            return@withContext
        }
        val tmp = DocumentsContract.createDocument(cr, docUri(paiId), "application/octet-stream", "$nome.tmp") ?: error("a pasta não aceitou um arquivo novo")
        cr.openOutputStream(tmp)?.use { it.write(bytes) } ?: error("não foi possível gravar $nome")
        val renomeado = runCatching { DocumentsContract.renameDocument(cr, tmp, nome) }.getOrNull()
        if (renomeado == null) {
            // A pasta não sabe renomear: grava direto com o nome final e tira o temporário (que é nosso).
            runCatching { DocumentsContract.deleteDocument(cr, tmp) }
            val doc = DocumentsContract.createDocument(cr, docUri(paiId), "application/octet-stream", nome) ?: error("a pasta não aceitou um arquivo novo")
            cr.openOutputStream(doc)?.use { it.write(bytes) } ?: error("não foi possível gravar $nome")
        }
    }

    /**
     * "Testar pasta": SÓ LÊ, pela permissão já salva (sem abrir o seletor). Lista a pasta escolhida e as
     * subpastas NKote-Sync e NKote-PC, e mostra o arquivo mais novo e a hora. Nunca grava nem apaga nada.
     */
    fun testar(): String = runCatching {
        if (cr.persistedUriPermissions.none { it.uri == arvore && it.isReadPermission }) {
            return "O app não tem mais a permissão desta pasta. Toque em \"Trocar pasta\" e escolha-a de novo."
        }
        val antes = varrerTudo()
        // v0.11.3: a mesma leitura de novo, depois de pedir ao Drive a lista nova de NKote-Sync, lotes e
        // das pastas dos aparelhos. Mostra se o Drive aceitou o pedido e se a lista mudou (ADR 0044).
        val pedidos = antes.pastasDaSync.map { pedirListaNova(it) }
        val depois = varrerTudo()
        val noSync = depois.arquivos.count { it.caminho.startsWith("$RAIZ/") }
        val maisNovo = depois.arquivos.filter { it.modificado > 0 }.maxByOrNull { it.modificado }
        buildString {
            append("Pasta lida sem problemas: ${depois.arquivos.size} arquivo(s)")
            append(if (depois.temSync) ", $noSync em NKote-Sync." else ". A subpasta NKote-Sync ainda não existe (ela é criada ao ligar).")
            maisNovo?.let { append("\nO mais novo: ${it.caminho}, de ${Formatos.dataHora(it.modificado)}.") }
            ultimoLoteDoPc(depois.arquivos)?.let { append("\nÚltimo arquivo do PC que o celular enxerga: ${it.caminho.substringAfterLast('/').removeSuffix(".json")}, de ${Formatos.dataHora(it.modificado)}.") }
            if (pedidos.isNotEmpty()) append("\n").append(resumoDosPedidos(pedidos, antes.arquivos.map { it.caminho }, depois.arquivos.map { it.caminho }))
        }
    }.getOrElse { "Não foi possível ler a pasta: ${it.message ?: it.javaClass.simpleName}. Toque em \"Trocar pasta\" e escolha-a de novo." }

    private data class Arquivo(val caminho: String, val modificado: Long)
    private class Varredura(val arquivos: List<Arquivo>, val temSync: Boolean, val pastasDaSync: List<String>)

    /** Lista a pasta escolhida, NKote-Sync (até as pastas dos aparelhos) e NKote-PC. Só lê. */
    private fun varrerTudo(): Varredura {
        val arquivos = mutableListOf<Arquivo>()
        val pastasDaSync = mutableListOf<String>()
        var temSync = false
        fun varrer(id: String, prefixo: String, nivel: Int) {
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, id)
            val colunas = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
            consultar(uri, colunas) {
                while (it.moveToNext()) {
                    val nome = it.getString(1) ?: continue
                    if (it.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        val ehSync = nivel == 0 && mesmoNomeDePasta(nome, RAIZ)
                        if (ehSync) temSync = true
                        // NKote-Sync, lotes e as pastas dos aparelhos (as que a sincronização lista).
                        val niveis = prefixo.split('/').filter { n -> n.isNotEmpty() }
                        val daSync = ehSync ||
                            (nivel == 1 && mesmoNomeDePasta(niveis[0], RAIZ) && mesmoNomeDePasta(nome, Sincronizador.LOTES)) ||
                            (nivel == 2 && mesmoNomeDePasta(niveis[0], RAIZ) && mesmoNomeDePasta(niveis[1], Sincronizador.LOTES))
                        if (daSync) pastasDaSync += it.getString(0)
                        if (nivel < 3 && (nivel > 0 || ehSync || nome == "NKote-PC")) varrer(it.getString(0), "$prefixo$nome/", nivel + 1)
                    } else if (!nome.endsWith(".tmp")) {
                        arquivos += Arquivo(prefixo + nome, if (it.isNull(3)) 0 else it.getLong(3))
                    }
                }
            } ?: error("a pasta não respondeu")
        }
        varrer(DocumentsContract.getTreeDocumentId(arvore), "", 0)
        return Varredura(arquivos, temSync, pastasDaSync)
    }

    /** O lote de número mais alto em NKote-Sync/lotes/pc-…/ que o celular enxerga. */
    private fun ultimoLoteDoPc(arquivos: List<Arquivo>): Arquivo? = arquivos.mapNotNull { a ->
        val p = a.caminho.split('/')
        val seq = p.getOrNull(3)?.let(Sincronizador::seqDoNome)
        if (p.size == 4 && seq != null && mesmoNomeDePasta(p[0], RAIZ) && mesmoNomeDePasta(p[1], Sincronizador.LOTES) && p[2].startsWith("pc")) a to seq else null
    }.maxByOrNull { it.second }?.first

    companion object {
        const val RAIZ = "NKote-Sync"
        /** Quantas vezes perguntar de novo uma listagem que veio "carregando". */
        const val TENTATIVAS = 3

        /** "Testar pasta": o que o Drive fez com o pedido de lista nova e se a lista mudou (para a ADR 0044). */
        fun resumoDosPedidos(pedidos: List<PedidoDeListaNova>, antes: List<String>, depois: List<String>): String {
            val aceitos = pedidos.count { it.aceito == true }
            val erro = pedidos.firstNotNullOfOrNull { it.erro }
            val novos = (depois - antes.toSet()).map { it.substringAfterLast('/') }
            return buildString {
                append("Pedido de lista nova ao Drive (${pedidos.size} pasta(s)): ")
                append(
                    when {
                        aceitos > 0 -> "aceito em $aceitos; o Drive avisou que terminou em ${pedidos.count { it.avisou }}."
                        erro != null -> "o Drive deu erro ($erro)."
                        else -> "o Drive não aceitou (respondeu false)."
                    },
                )
                append(if (novos.isEmpty()) " A lista não mudou depois do pedido." else " A lista mudou depois do pedido: apareceu ${novos.take(5).joinToString()}.")
            }
        }
    }
}

@OptIn(FlowPreview::class)
object SincronizacaoPessoal {
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("sincronizacao", Context.MODE_PRIVATE)
    fun pastaUri(context: Context): String? = prefs(context).getString("pasta", null)
    fun guardarPasta(context: Context, uri: String) = prefs(context).edit().putString("pasta", uri).apply()

    @Volatile private var sincronizador: Sincronizador? = null
    @Volatile private var uriDoSincronizador: String? = null
    @Volatile private var pastaDoSincronizador: PastaDaSincronizacaoAndroid? = null

    /** v0.13 (ADR 0048): as presenças dos outros aparelhos lidas na última sincronização (o selo lê daqui). */
    fun presencas(context: Context) = ArquivoDePresencas(File(context.applicationContext.filesDir, "presencas.json"))

    /**
     * v0.13 (ADR 0047): a base que o outro aparelho publicou depois que este entrou (começou do zero,
     * ficou com os dados dele ou ligou de novo). A Início mostra a faixa; nada muda sem o dono confirmar.
     */
    val baseNova = MutableStateFlow<InfoDaBase?>(null)

    /** A pasta da sincronização (a mesma do sincronizador), para a base nova e o "Ligar". */
    fun pasta(context: Context, c: com.hkawzz.nkote.AppContainer): PastaDaSincronizacaoAndroid? =
        sincronizador(context, c)?.let { pastaDoSincronizador }

    /** v1.0.0 (item 9): quantas sincronizações estão esperando a pasta agora (o selo mostra "Buscando…"). */
    val buscando = MutableStateFlow(0)

    /** Sincroniza e confere se o outro aparelho publicou uma base nova. Usado por todos os caminhos. */
    suspend fun sincronizarAgora(context: Context, c: com.hkawzz.nkote.AppContainer): Sincronizador.Resultado? {
        // v0.13 (item 5, ADR 0050): com uma simulação aberta, a sincronização fica pausada.
        if ((context.applicationContext as? NkPayAplicacao)?.simulacoes?.ativa == true) return null
        val s = sincronizador(context, c) ?: return null
        return comAviso {
            val r = s.sincronizar()
            if (r.situacao != Sincronizador.Situacao.FALHA) runCatching { baseNova.value = s.baseNovaNaPasta() }
            r
        }
    }

    /** Conta [acao] como "buscando" enquanto ela roda, mesmo que falhe ou seja interrompida. */
    internal suspend fun <T> comAviso(acao: suspend () -> T): T {
        buscando.update { it + 1 }
        try { return acao() } finally { buscando.update { it - 1 } }
    }

    /**
     * v1.0.0 (item 9, ADR 0061): com o app na tela, busca NA HORA em que ele aparece (ao abrir e ao
     * voltar), depois a cada [cadaMs], e 2 s depois de cada mudança feita aqui ([mudancas]). Antes, ao
     * voltar, a busca ia para a fila do Android, que podia demorar, e o ciclo só começava 1 minuto depois.
     */
    internal suspend fun enquantoNaTela(dono: LifecycleOwner, mudancas: Flow<*>, cadaMs: Long = 60_000, sincronizar: suspend () -> Unit) {
        dono.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { mudancas.drop(1).debounce(2_000).collect { sincronizar() } }
            while (true) {
                sincronizar()
                delay(cadaMs)
            }
        }
    }

    /** Um por processo: a cópia "antes do primeiro lote" é feita uma vez por sessão. */
    fun sincronizador(context: Context, c: com.hkawzz.nkote.AppContainer): Sincronizador? {
        val app = context.applicationContext
        val uri = pastaUri(app) ?: return null
        sincronizador?.takeIf { uriDoSincronizador == uri }?.let { return it }
        val copias = CopiasAntesDeSincronizar(File(app.filesDir, "antes-de-sincronizar"), c.backup, c.relogio)
        val pasta = PastaDaSincronizacaoAndroid(app, uri)
        return Sincronizador(c.banco, c.relogio, pasta, copiaAntesDeAplicar = { copias.fazer() }, presencas = presencas(app))
            .also { sincronizador = it; uriDoSincronizador = uri; pastaDoSincronizador = pasta }
    }

    fun agora(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork("sincronizar", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SincronizacaoWorker>().build())
    }

    fun agendarPeriodica(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "sincronizar-15min", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<SincronizacaoWorker>(15, TimeUnit.MINUTES).build(),
        )
    }

    fun cancelarPeriodica(context: Context) = WorkManager.getInstance(context).cancelUniqueWork("sincronizar-15min")

    /** Desliga sem depender da pasta (ela pode ter sumido). Cada aparelho fica com os seus dados. */
    suspend fun desligar(context: Context, c: com.hkawzz.nkote.AppContainer) {
        Sincronizador(c.banco, c.relogio, PastaVazia).desligar()
        cancelarPeriodica(context)
        baseNova.value = null
    }

    /** Com o app na tela, [enquantoNaTela]; ao ir para segundo plano e a cada 15 min, pelo WorkManager. */
    fun iniciar(app: android.app.Application) {
        // v0.10: a cópia para o PC parou; a tarefa antiga, se ainda estiver na fila, sai.
        WorkManager.getInstance(app).cancelUniqueWork("copia-para-pc")
        if (pastaUri(app) != null) agendarPeriodica(app)
        val dono = ProcessLifecycleOwner.get()
        dono.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { if (pastaUri(app) != null) agora(app) }
        })
        // v0.11.2: com o app aberto, sincroniza logo depois de cada lançamento (2 s sem mudar nada) e
        // busca o que veio do PC a cada 1 minuto, como o PC faz. Antes, um lançamento só saía ao sair do
        // app, e o que o PC mandava só chegava ao abrir de novo: parecia sempre "um atrás".
        val container = (app as? NkPayAplicacao)?.container ?: return
        dono.lifecycleScope.launch {
            enquantoNaTela(dono, container.banco.sincronizacaoDao().observarUltimaPosicaoDaAuditoria()) { sincronizarAqui(app, container) }
        }
    }

    /** Dentro do app (sem o WorkManager, que pode atrasar). Desligada: sai sem fazer nada. */
    private suspend fun sincronizarAqui(app: android.app.Application, c: com.hkawzz.nkote.AppContainer) {
        if (pastaUri(app) == null) return
        withContext(Dispatchers.IO) { runCatching { sincronizarAgora(app, c) } }
    }
}

class SincronizacaoWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? NkPayAplicacao ?: return Result.success()
        runCatching { SincronizacaoPessoal.sincronizarAgora(app, app.container) }
        // O resultado fica registrado no banco; a tarefa termina como sucesso para não repetir sem fim.
        return Result.success()
    }
}

/** Mais → Backup → "Sincronizar com o PC" (só na versão pessoal). */
@Composable
fun SecaoSincronizacaoPessoal() {
    val context = LocalContext.current
    val container = LocalContainer.current
    val escopo = rememberCoroutineScope()
    val estado by container.banco.estadoDaSincronizacaoDao().observar().collectAsState(initial = null)
    val dispositivos by container.banco.estadoDaSincronizacaoDao().observarDispositivos().collectAsState(initial = emptyList())
    var versao by remember { mutableIntStateOf(0) }
    var rodando by remember { mutableStateOf(false) }
    var mensagem by remember { mutableStateOf<String?>(null) }
    var confirmarDesligar by remember { mutableStateOf(false) }
    // v0.13 (ADR 0047): os dois têm dados diferentes; o dono escolhe.
    var conflito by remember { mutableStateOf<AoLigar.Conflito?>(null) }
    val pasta = remember(versao) { SincronizacaoPessoal.pastaUri(context) }
    val sugerida by produceState<String?>(null) { value = container.backupAutomatico.atual().pastaUri }

    fun ligador(): LigarNoCelular {
        val s = SincronizacaoPessoal.sincronizador(context, container) ?: error("Escolha a pasta primeiro.")
        return LigarNoCelular(context, container, s, SincronizacaoPessoal.pasta(context, container)!!)
    }

    /** Roda [acao] fora da tela; a mensagem que ela devolve aparece no cartão. */
    fun rodar(acao: suspend () -> String?) {
        rodando = true; mensagem = null
        escopo.launch {
            mensagem = runCatching { withContext(Dispatchers.IO) { acao() } }.getOrElse { "Não foi possível: ${it.message ?: it.javaClass.simpleName}" }
            if (SincronizacaoPessoal.pastaUri(context) != null && container.banco.estadoDaSincronizacaoDao().buscar() != null) SincronizacaoPessoal.agendarPeriodica(context)
            rodando = false
        }
    }

    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            SincronizacaoPessoal.guardarPasta(context, uri.toString()); versao++
        }
    }
    // Ligar exige um backup manual feito AGORA (o arquivo que a pessoa guarda), antes de qualquer coisa.
    // v0.13: depois, o que fazer depende da pasta e dos dados daqui (a tabela da ADR 0047).
    val backupELigar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) { mensagem = "Sem o backup, a sincronização não foi ligada."; return@rememberLauncherForActivityResult }
        rodar {
            context.contentResolver.openOutputStream(uri)?.use { container.backup.exportar(it, incluirRascunhos = true) } ?: error("Não foi possível gravar o backup.")
            val l = ligador()
            when (val a = l.avaliar()) {
                AoLigar.PastaVazia -> { l.publicar(); "Backup salvo e sincronização ligada. Este celular foi o primeiro: agora ligue no NKote do PC, com a mesma pasta NKote-Sync." }
                is AoLigar.Importar -> { l.importar(a.info, a.bytes); "Backup salvo e sincronização ligada. Os dados que estavam na pasta chegaram a este celular." }
                is AoLigar.JaIguais -> { l.entrar(a.info); "Backup salvo e sincronização ligada. Os dois já tinham os mesmos dados." }
                is AoLigar.Conflito -> { conflito = a; "Backup salvo. Os dois têm dados diferentes: escolha com quais ficar." }
            }
        }
    }

    NkCabecalhoSecao("Sincronizar com o PC")
    NkCard {
        Column(Modifier.padding(Espaco.l), verticalArrangement = Arrangement.spacedBy(Espaco.xs)) {
            val e = estado
            if (e == null) {
                Text(
                    "O celular e o NKote do computador ficam com os mesmos dados: o que você lançar num aparece no outro. Tudo passa por uma subpasta NKote-Sync da pasta escolhida (use uma pasta do Google Drive). Pode ligar primeiro aqui ou no PC. Para ligar, o app pede um backup antes.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pasta == null && sugerida != null) {
                    NkBotaoSecundario("Usar a pasta do backup automático", { SincronizacaoPessoal.guardarPasta(context, sugerida!!); versao++ })
                }
                Text(if (pasta == null) "Nenhuma pasta escolhida." else "Pasta escolhida (os arquivos vão para NKote-Sync dentro dela).", style = MaterialTheme.typography.bodyMedium)
                NkBotaoSecundario(if (pasta == null) "Escolher pasta" else "Trocar pasta", { escolher.launch(null) }, habilitado = !rodando)
                NkBotaoPrimario("Fazer backup e ligar", { backupELigar.launch(container.backup.nomeSugerido()) }, habilitado = !rodando && pasta != null)
            } else {
                Text("Ligada neste aparelho (${e.dispositivoId}).", style = MaterialTheme.typography.bodyMedium)
                val (texto, cor) = when (e.ultimoResultado) {
                    "PAUSADA" -> "Pausada: ${e.ultimaMensagem.orEmpty()}" to Amarelo
                    "FALHA" -> "A última tentativa falhou: ${e.ultimaMensagem.orEmpty()}" to RosaDespesa
                    else -> (e.ultimaSincronizacaoEm?.let { "Última sincronização: ${Formatos.dataHora(it)}" } ?: "Ainda não sincronizou.") to VerdeEntrada
                }
                Text(texto, style = MaterialTheme.typography.bodySmall, color = cor)
                // v0.11.3: dá para ver na hora se o que foi lançado no PC chegou.
                val doPc = dispositivos.filter { it.dispositivoId != e.dispositivoId && it.dispositivoId.startsWith("pc") && it.ultimoSeqAplicado > 0 }.maxByOrNull { it.atualizadoEm }
                Text(
                    doPc?.let { "Último lote recebido do PC: ${it.ultimoSeqAplicado}, de ${Formatos.dataHora(it.atualizadoEm)}." } ?: "Nenhum lote recebido do PC ainda.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (e.ultimoResultado == "OK" && e.ultimaMensagem != null) Text(e.ultimaMensagem!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (a in Sincronizador.lerAvisos(e)) {
                    Text("Atenção: depois de sincronizar, ${a.nome} ficou com ${Dinheiro.formatar(a.saldo)}. Confira os lançamentos dos dois aparelhos.", style = MaterialTheme.typography.bodySmall, color = Amarelo)
                }
                NkBotaoPrimario("Sincronizar agora", {
                    rodar {
                        val r = SincronizacaoPessoal.sincronizarAgora(context, container)
                        when (r?.situacao) {
                            Sincronizador.Situacao.OK -> "Sincronizado: ${r.enviados} enviada(s), ${r.aplicados} recebida(s)."
                            null -> "Escolha a pasta de novo."
                            else -> null
                        }
                    }
                }, habilitado = !rodando)
                NkBotaoSecundario("Desligar a sincronização", { confirmarDesligar = true }, habilitado = !rodando)
            }
            if (pasta != null) {
                NkBotaoSecundario("Testar pasta", { rodar { PastaDaSincronizacaoAndroid(context, pasta).testar() } }, habilitado = !rodando)
            }
            Text(
                "As cópias nkote-pc antigas continuam na pasta NKote-PC; o celular não cria mais nenhuma.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            mensagem?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    conflito?.let { cf ->
        DialogoDeConflito(
            cf, rodando,
            aoFicarComCelular = {
                conflito = null
                rodar { ligador().publicar(MotivoDaBase.ESCOLHA); "Pronto: a pasta agora tem os dados deste celular. No PC aparece um aviso, e ele só troca os dados de lá quando você confirmar (guardando antes uma cópia)." }
            },
            aoFicarComPc = {
                conflito = null
                rodar { val (onde, _) = ligador().ficarComOsDaPasta(cf.info, cf.bytes); "Pronto: este celular agora tem os dados do PC. Os dados de antes ficaram em $onde." }
            },
            aoComecarDoZero = {
                conflito = null
                rodar { val (onde, _) = ligador().comecarDoZero(); "Pronto: este celular começou do zero. Os dados de antes ficaram em $onde. No PC, confirme o aviso \"O outro aparelho começou do zero\"." }
            },
            aoCancelar = { conflito = null; mensagem = "Nada foi ligado. Os dados daqui e os da pasta continuam como estavam." },
        )
    }
    if (confirmarDesligar) {
        AlertDialog(
            onDismissRequest = { confirmarDesligar = false },
            title = { Text("Desligar a sincronização?") },
            text = { Text("Cada aparelho continua com os seus dados e segue sozinho. Nada é apagado, nem aqui nem na pasta. Para ligar de novo, use \"Fazer backup e ligar\".") },
            confirmButton = {
                TextButton({
                    confirmarDesligar = false
                    escopo.launch { SincronizacaoPessoal.desligar(context, container) }
                }) { Text("Desligar") }
            },
            dismissButton = { TextButton({ confirmarDesligar = false }) { Text("Cancelar") } },
        )
    }
}