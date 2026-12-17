package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Natureza
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

// =====================================================================================
// v0.11 (fase 2 do PC, ADR 0043): sincronização entre o celular e o PC por uma pasta comum
// (Google Drive), sem servidor, sem login e sem API.
//
// NKote-Sync/
//   base/   nkote-base-<dispositivo>-<data>.nkote  +  .json (a ficha: baseId, sha256)
//   lotes/<dispositivoId>/lote-000001.json, lote-000002.json, ...   (imutáveis)
//
// - Cada aparelho só grava os SEUS arquivos e nunca edita nem apaga o de outro: o Drive nunca
//   cria "cópias em conflito".
// - Os lotes saem da auditoria (gravada na mesma transação de cada alteração): o registro
//   inteiro DEPOIS da alteração. O que veio de outro aparelho não é reenviado.
// - Conflito: vence o atualizadoEm maior; no empate, o dispositivoId maior. Nunca apaga linha.
// - Esquema mais novo num lote: pausa sem aplicar nada (e sem descartar nada).
// - Antes do primeiro lote aplicado em cada sessão: uma cópia do banco local (mantém 5).
// =====================================================================================

/** A pasta comum (no celular, a do seletor do Android; no PC, uma pasta do disco). Caminhos com "/". */
interface PastaDeSincronizacao {
    /** Nomes dentro de [caminho] (arquivos e pastas), sem os temporários `.tmp`. Vazio se não existe. */
    suspend fun listar(caminho: String): List<String>

    /** O conteúdo do arquivo, ou null se ele não existe (ainda). */
    suspend fun ler(caminho: String): ByteArray?

    /**
     * Grava o arquivo (cria as pastas que faltam): primeiro um `.tmp`, depois o nome final.
     *
     * v0.11.1: o Drive pode guardar DUAS pastas com o mesmo nome quando os dois aparelhos a criam antes
     * de ele juntar (no PC a segunda aparece como "lotes (1)"). Toda implementação trata as pastas
     * de mesmo nome ([mesmoNomeDePasta]) como uma só: listar junta, ler procura em todas, gravar usa
     * uma que já existe.
     */
    suspend fun gravar(caminho: String, bytes: ByteArray)

    /**
     * v0.11.3: chamado no começo de cada sincronização. No celular, cada pasta listada pede ao Drive a
     * lista nova uma vez por sincronização (e não uma vez por leitura). No disco do PC não faz nada.
     */
    suspend fun comecarRodada() {}
}

/** "lotes", "lotes (1)", "lotes (2)"… valem como a mesma pasta "lotes" (cópias criadas pelo Drive). */
fun mesmoNomeDePasta(nome: String, alvo: String): Boolean =
    nome == alvo || (nome.startsWith("$alvo (") && nome.endsWith(")") && nome.substring(alvo.length + 2, nome.length - 1).all { it.isDigit() } && nome.length > alvo.length + 3)

@Serializable
data class AlteracaoNoLote(
    val tabela: String,
    val id: String,
    val atualizadoEm: Long,
    val grupoId: String,
    val operacao: String,
    val resumo: String,
    /** O registro inteiro depois da alteração (o JSON da auditoria). */
    val registro: JsonElement,
)

@Serializable
data class Lote(
    val formato: Int = 1,
    val dispositivoId: String,
    val baseId: String,
    val seq: Long,
    val versaoBanco: Int,
    val criadoEm: Long,
    val alteracoes: List<AlteracaoNoLote>,
)

/** A ficha da base: gravada DEPOIS do `.nkote`, então se ela existe o arquivo já está completo. */
@Serializable
data class InfoDaBase(
    val formato: Int = 1,
    val baseId: String,
    val dispositivoId: String,
    val versaoBanco: Int,
    val criadoEm: Long,
    /** Nome do `.nkote` na pasta base/. */
    val arquivo: String,
    val sha256: String,
    /** v0.13 (ADR 0047): por que a base foi publicada ([MotivoDaBase]); fichas antigas valem como "ligar". */
    val motivo: String = MotivoDaBase.LIGAR,
)

/** "Depois de sincronizar, a conta Pix ficou com R$ −40,00." */
@Serializable
data class AvisoDeSaldo(val contaId: String, val nome: String, val saldo: Long)

/**
 * Relógio que nunca volta: `max(agora, maior atualizadoEm já visto + 1)`. Assim um aparelho com o
 * relógio atrasado não perde conflitos e cada gravação tem um instante único e crescente.
 */
class RelogioDaSincronizacao(private val base: Relogio) : Relogio {
    private var piso = 0L

    @Synchronized override fun agora(): Long = maxOf(base.agora(), piso + 1).also { piso = it }
    @Synchronized fun viu(instante: Long) { if (instante > piso) piso = instante }
    override fun hoje() = base.hoje()
    override fun novoId(): String = base.novoId()
}

/** Cópias do banco local antes de aplicar lotes (`antes-de-sincronizar-*.nkote`; mantém as [manter] mais novas). */
class CopiasAntesDeSincronizar(private val pasta: File, private val backup: BackupServico, private val relogio: Relogio, private val manter: Int = 5) {
    suspend fun fazer() {
        pasta.mkdirs()
        File(pasta, "antes-de-sincronizar-${relogio.agora()}.nkote").outputStream().use { backup.exportar(it, marcarComoUltimo = false) }
        pasta.listFiles { f -> f.name.startsWith("antes-de-sincronizar-") }
            ?.sortedByDescending { it.name.removePrefix("antes-de-sincronizar-").removeSuffix(".nkote").toLongOrNull() ?: 0 }
            ?.drop(manter)?.forEach { it.delete() }
    }

    fun listar(): List<File> = pasta.listFiles { f -> f.name.startsWith("antes-de-sincronizar-") }?.sortedByDescending { it.name }.orEmpty()
}

class Sincronizador(
    private val banco: NkPayBanco,
    private val relogio: Relogio,
    private val pasta: PastaDeSincronizacao,
    /** Uma cópia do banco local, feita antes do primeiro lote aplicado nesta sessão. */
    private val copiaAntesDeAplicar: suspend () -> Unit = {},
    private val limitePorLote: Int = 500,
    /** A versão do banco deste aparelho (nos testes, simula um aparelho que ainda não atualizou). */
    private val versaoLocal: Int = NkPayBanco.VERSAO,
    /** v0.13: onde ficam as presenças lidas dos outros aparelhos (o selo lê daqui). */
    val presencas: GuardaDePresencas = PresencasEmMemoria(),
    /** v0.13: false só na cópia temporária do "outro lado" (ela nunca grava na pasta). */
    private val gravarPresenca: Boolean = true,
) {
    enum class Situacao { OK, PAUSADA, FALHA, DESLIGADA }

    data class Resultado(
        val situacao: Situacao,
        val enviados: Int = 0,
        val aplicados: Int = 0,
        val mensagem: String? = null,
        val avisos: List<AvisoDeSaldo> = emptyList(),
    )

    private val dao = banco.sincronizacaoDao()
    private val estado = banco.estadoDaSincronizacaoDao()
    private var copiaFeita = false
    /** A última presença gravada nesta sessão (para não regravar igual a cada minuto). */
    private var presencaGravada: Presenca? = null

    // ------------------------------------------------------------------ ligar e entrar

    /**
     * Publica a base deste aparelho na pasta e liga a sincronização (v0.13: o celular ou o PC, o que
     * ligar primeiro, ou o lado escolhido num conflito). O celular pede um backup manual ANTES de
     * chamar isto. [exportarBase] grava o `.nkote` (o mesmo formato do backup).
     */
    suspend fun ligar(prefixo: String, motivo: String = MotivoDaBase.LIGAR, exportarBase: suspend (OutputStream) -> Unit): InfoDaBase = trava.withLock {
        val dispositivoId = "$prefixo-${UUID.randomUUID().toString().take(8)}"
        val baseId = UUID.randomUUID().toString()
        // A posição vem ANTES da foto: uma alteração no meio vai na base e no 1º lote (aplicar de novo não muda nada).
        val posicao = dao.ultimaPosicaoDaAuditoria()
        val bytes = ByteArrayOutputStream().also { exportarBase(it) }.toByteArray()
        val agora = relogio.agora()
        val nome = "nkote-base-$dispositivoId-${carimbo(agora)}"
        val info = InfoDaBase(baseId = baseId, dispositivoId = dispositivoId, versaoBanco = NkPayBanco.VERSAO, criadoEm = agora, arquivo = "$nome.nkote", sha256 = sha256(bytes), motivo = motivo)
        pasta.gravar("$BASE/$nome.nkote", bytes)
        pasta.gravar("$BASE/$nome.json", json.encodeToString(InfoDaBase.serializer(), info).toByteArray())
        // v0.11.1: a pasta dos lotes nasce junto com a base, então o PC (que só entra depois de baixar a
        // base) a encontra pronta e não cria uma segunda.
        pasta.gravar("$LOTES/$LEIA_ME", "Pasta dos lotes do NKote. Não apague nem mova nada daqui.".toByteArray())
        banco.withTransaction {
            estado.esquecerDispositivos()
            estado.salvar(novoEstado(dispositivoId, baseId, posicao, agora))
        }
        info
    }

    // ------------------------------------------------------------------ v0.13: ligar em qualquer ordem

    /**
     * O que fazer ao ligar (ADR 0047, tabela do item 2.2). Só lê: nada muda aqui nem na pasta.
     *
     * Para saber o que o outro lado tem, monta numa cópia temporária ([bancoTemporario], que é
     * fechado no fim) a base mais nova da pasta com os lotes dela, como faria ao importar, por uma
     * [PastaSomenteLeitura]. [aparelhoDaqui] é o nome deste aparelho no quadro do conflito.
     * @throws BackupServico.BackupInvalido se a base da pasta é de um NKote mais novo.
     */
    suspend fun avaliarAoLigar(aparelhoDaqui: String, bancoTemporario: () -> NkPayBanco, pastaDeTrabalho: File): AoLigar {
        pasta.comecarRodada()
        val (info, bytes) = baseMaisRecente(pasta) ?: run {
            // Uma base que ainda está chegando (ficha sem o .nkote inteiro, ou o .nkote sem a ficha) não é
            // "pasta vazia": publicar agora criaria duas bases concorrentes.
            if (pasta.listar(BASE).any { it.endsWith(".json") || it.endsWith(BackupServico.EXTENSAO) }) throw BaseIncompleta()
            return AoLigar.PastaVazia
        }
        if (!ConteudoDoBanco.temDados(banco)) return AoLigar.Importar(info, bytes)
        val outro = bancoTemporario()
        try {
            val r = montarDaPasta(outro, info, bytes, pastaDeTrabalho)
            if (r.situacao == Situacao.PAUSADA) throw BackupServico.BackupInvalido(r.mensagem ?: "O outro aparelho tem um NKote mais novo.")
            if (ConteudoDoBanco.mesmosDados(banco, outro)) return AoLigar.JaIguais(info)
            val quem = ultimoAutor(info)
            return AoLigar.Conflito(info, bytes, ConteudoDoBanco.resumo(banco, relogio, aparelhoDaqui), ConteudoDoBanco.resumo(outro, relogio, quem))
        } finally {
            outro.close()
        }
    }

    /** Restaura a base em [destino] (vazio) e aplica os lotes dela, só lendo a pasta. */
    private suspend fun montarDaPasta(destino: NkPayBanco, info: InfoDaBase, bytes: ByteArray, pastaDeTrabalho: File): Resultado {
        val copias = File(pastaDeTrabalho, "espiar-copias")
        try {
            val servico = BackupServico(destino, relogio, "espiar", copias, RegistroDeBackupEmMemoria())
            servico.restaurar(servico.ler(bytes.inputStream()))
            val espiao = Sincronizador(destino, relogio, PastaSomenteLeitura(pasta), versaoLocal = versaoLocal, gravarPresenca = false)
            espiao.entrarSemTrava(info, "espiar")
            return espiao.receber(espiao.estado.buscar()!!)
        } finally {
            copias.deleteRecursively()
        }
    }

    /** O aparelho que mexeu por último nos dados da pasta: o do lote mais novo, ou o autor da base. */
    private suspend fun ultimoAutor(info: InfoDaBase): String {
        var quem = info.dispositivoId
        var quando = info.criadoEm
        for (outro in pasta.listar(LOTES).filter { '.' !in it }) {
            val ultimo = pasta.listar("$LOTES/$outro").mapNotNull(::seqDoNome).maxOrNull() ?: continue
            val lote = pasta.ler(caminhoDoLote(outro, ultimo))?.let { runCatching { json.decodeFromString(Lote.serializer(), it.toString(Charsets.UTF_8)) }.getOrNull() } ?: continue
            if (lote.baseId == info.baseId && lote.criadoEm > quando) { quem = outro; quando = lote.criadoEm }
        }
        return quem
    }

    /**
     * Troca os dados deste banco pelos da pasta (base + lotes) e entra na sincronização. Usado pelo
     * celular (o PC monta um arquivo novo, ver o app do PC) e pelos testes. As tabelas só deste
     * aparelho (notificações) ficam. Antes, [backup] guarda a cópia automática "antes de restaurar";
     * a cópia `antes-da-escolha` e a do banco antigo são feitas pelo app ANTES de chamar isto.
     */
    suspend fun importarNoLugar(info: InfoDaBase, bytes: ByteArray, backup: BackupServico, prefixo: String): Resultado {
        backup.restaurar(backup.ler(bytes.inputStream()), manterTabelasDoAparelho = true)
        entrar(info, prefixo)
        prepararRelogio()
        return sincronizar()
    }

    /**
     * A base mais nova da pasta, se for de outra sincronização (o outro aparelho publicou depois que
     * este entrou). Só lê as fichas (pequenas), não os `.nkote`: roda a cada sincronização.
     */
    suspend fun baseNovaNaPasta(): InfoDaBase? {
        val e = estado.buscar() ?: return null
        return fichas(pasta).maxByOrNull { it.criadoEm }?.takeIf { it.baseId != e.baseId && it.criadoEm > e.ligadaEm }
    }

    /**
     * PC: depois de importar a base para o banco próprio, registra a entrada. Tudo o que veio na
     * base conta como já enviado; o celular conta como aplicado até o começo.
     */
    suspend fun entrar(info: InfoDaBase, prefixo: String = "pc") = trava.withLock { entrarSemTrava(info, prefixo) }

    private suspend fun entrarSemTrava(info: InfoDaBase, prefixo: String) {
        val agora = relogio.agora()
        banco.withTransaction {
            estado.esquecerDispositivos()
            estado.salvar(novoEstado("$prefixo-${UUID.randomUUID().toString().take(8)}", info.baseId, dao.ultimaPosicaoDaAuditoria(), agora))
            estado.salvarDispositivo(SincDispositivoEntidade(info.dispositivoId, 0, agora))
        }
    }

    /** Ao abrir o app: o relógio parte do maior atualizadoEm do banco (chame antes de qualquer lançamento). */
    suspend fun prepararRelogio() {
        (relogio as? RelogioDaSincronizacao)?.viu(dao.maiorAtualizadoEm() ?: 0)
    }

    suspend fun desligar() = trava.withLock {
        banco.withTransaction { estado.desligar(); estado.esquecerDispositivos() }
    }

    private fun novoEstado(dispositivoId: String, baseId: String, posicao: Long, agora: Long) = SincronizacaoEntidade(
        dispositivoId = dispositivoId, baseId = baseId, ligadaEm = agora, ultimoSeqEnviado = 0, ultimaPosicaoEnviada = posicao,
        lotePendente = null, ultimaSincronizacaoEm = null, ultimoResultado = null, ultimaMensagem = null, avisos = null, atualizadoEm = agora,
    )

    // ------------------------------------------------------------------ sincronizar

    /** Envia o que mudou aqui e aplica o que veio dos outros. Nunca lança: o erro vira [Situacao.FALHA]. */
    suspend fun sincronizar(): Resultado = trava.withLock {
        val inicial = estado.buscar() ?: return@withLock Resultado(Situacao.DESLIGADA)
        (relogio as? RelogioDaSincronizacao)?.viu(dao.maiorAtualizadoEm() ?: 0)
        val resultado = try {
            pasta.comecarRodada()
            val enviados = enviar()
            receber(inicial).copy(enviados = enviados).also {
                // v0.13: a presença vai depois dos lotes. Se a pasta falhar só nela, a sincronização valeu.
                if (gravarPresenca && it.situacao == Situacao.OK) runCatching { gravarPresenca() }
            }
        } catch (e: Exception) {
            Resultado(Situacao.FALHA, mensagem = "A pasta não respondeu: ${e.message ?: e::class.simpleName}")
        }
        val e = estado.buscar() ?: return@withLock resultado
        estado.salvar(
            e.copy(
                ultimaSincronizacaoEm = if (resultado.situacao == Situacao.OK) relogio.agora() else e.ultimaSincronizacaoEm,
                ultimoResultado = resultado.situacao.name,
                ultimaMensagem = resultado.mensagem,
                avisos = if (resultado.situacao == Situacao.OK) resultado.avisos.takeIf { it.isNotEmpty() }?.let { json.encodeToString(ListSerializer(AvisoDeSaldo.serializer()), it) } else e.avisos,
                atualizadoEm = relogio.agora(),
            ),
        )
        resultado
    }

    /** Monta e grava os lotes com as alterações feitas AQUI desde o último envio. */
    private suspend fun enviar(): Int {
        var enviados = 0
        while (true) {
            val e = estado.buscar() ?: return enviados
            if (e.lotePendente != null) {
                pasta.gravar(caminhoDoLote(e.dispositivoId, e.ultimoSeqEnviado), e.lotePendente.toByteArray())
                estado.salvar(e.copy(lotePendente = null))
                continue
            }
            val linhas = dao.auditoriaDesde(e.ultimaPosicaoEnviada, limitePorLote)
            if (linhas.isEmpty()) return enviados
            val alteracoes = linhas.mapNotNull { (_, a) ->
                if (a.origemDispositivoId != null || a.depois == null || TabelasSincronizadas.da(a.entidade) == null) return@mapNotNull null
                val registro = json.parseToJsonElement(a.depois)
                AlteracaoNoLote(a.entidade, a.entidadeId, atualizadoEmDe(a.entidade, registro), a.grupoId, a.operacao, a.resumo, registro)
            }
            val posicao = linhas.last().posicao
            if (alteracoes.isEmpty()) {
                estado.salvar(e.copy(ultimaPosicaoEnviada = posicao))
                continue
            }
            val seq = e.ultimoSeqEnviado + 1
            val lote = Lote(dispositivoId = e.dispositivoId, baseId = e.baseId, seq = seq, versaoBanco = NkPayBanco.VERSAO, criadoEm = relogio.agora(), alteracoes = alteracoes)
            val texto = json.encodeToString(Lote.serializer(), lote)
            // Primeiro guarda o lote montado: se a pasta falhar agora, o MESMO lote é gravado na próxima vez.
            val comPendente = e.copy(ultimoSeqEnviado = seq, ultimaPosicaoEnviada = posicao, lotePendente = texto)
            estado.salvar(comPendente)
            pasta.gravar(caminhoDoLote(e.dispositivoId, seq), texto.toByteArray())
            estado.salvar(comPendente.copy(lotePendente = null))
            enviados += alteracoes.size
        }
    }

    private suspend fun receber(e: SincronizacaoEntidade): Resultado {
        val mensagens = mutableListOf<String>()
        // 1. Lê tudo o que está pendente, em ordem, sem aplicar nada ainda.
        val pendentes = mutableListOf<Lote>()
        val lidas = mutableListOf<Presenca>()
        // Só as pastas dos aparelhos (o LEIA-ME e outros arquivos soltos têm ponto no nome).
        for (outro in pasta.listar(LOTES).filter { it != e.dispositivoId && '.' !in it }.sorted()) {
            var seq = (estado.dispositivo(outro)?.ultimoSeqAplicado ?: 0) + 1
            // v0.11.3: a lista da pasta do aparelho vem antes de ler. No celular, listar é o que pede ao Drive
            // a lista nova; e o maior número visível diz se falta algum lote no meio.
            val nomes = pasta.listar("$LOTES/$outro")
            val maiorVisivel = nomes.mapNotNull(::seqDoNome).maxOrNull() ?: 0
            // v0.13: a presença do outro (só a desta base); estragada ou de outra base é ignorada.
            if (PRESENCA in nomes) {
                pasta.ler("$LOTES/$outro/$PRESENCA")
                    ?.let { runCatching { json.decodeFromString(Presenca.serializer(), it.toString(Charsets.UTF_8)) }.getOrNull() }
                    ?.takeIf { it.dispositivoId == outro && it.baseId == e.baseId }?.let { lidas += it }
            }
            while (true) {
                val bytes = pasta.ler(caminhoDoLote(outro, seq))
                if (bytes == null) {
                    // O Drive mostra um lote mais novo, mas não entregou o esperado: espera, sem pular nenhum.
                    if (maiorVisivel > seq) mensagens += faltamArquivos(outro, e.dispositivoId)
                    break
                }
                val lote = runCatching { json.decodeFromString(Lote.serializer(), bytes.toString(Charsets.UTF_8)) }.getOrNull()
                if (lote == null || lote.dispositivoId != outro || lote.seq != seq) {
                    // Incompleto (o Drive ainda baixando) ou estragado: fica para a próxima vez, nunca é apagado.
                    mensagens += "Um arquivo de $outro ainda não está completo; ele será lido na próxima vez."
                    break
                }
                if (lote.baseId != e.baseId) break // de outra base (um começo antigo): ignorado
                pendentes += lote
                seq++
            }
        }
        if (gravarPresenca) presencas.salvar(lidas)
        // 2. Esquema mais novo: pausa e não aplica nada.
        if (pendentes.any { it.versaoBanco > versaoLocal }) {
            return Resultado(Situacao.PAUSADA, mensagem = "O outro aparelho tem um NKote mais novo. Atualize este aparelho para continuar sincronizando.")
        }
        // 3. Aplica, cada lote numa transação junto com a marca de até onde foi aplicado.
        var aplicados = 0
        if (pendentes.isNotEmpty() && !copiaFeita) {
            copiaAntesDeAplicar()
            copiaFeita = true
        }
        for (lote in pendentes) {
            banco.withTransaction {
                for (alt in lote.alteracoes) if (aplicar(alt, lote.dispositivoId, e.dispositivoId)) aplicados++
                estado.salvarDispositivo(SincDispositivoEntidade(lote.dispositivoId, lote.seq, relogio.agora()))
            }
        }
        return Resultado(Situacao.OK, aplicados = aplicados, mensagem = mensagens.distinct().joinToString("\n").ifEmpty { null }, avisos = avisosDeSaldo())
    }

    /** Aplica uma alteração de fora se ela vence a versão daqui. @return true se gravou. */
    private suspend fun aplicar(alt: AlteracaoNoLote, origem: String, eu: String): Boolean {
        val tabela = TabelasSincronizadas.da(alt.tabela) ?: return false
        return aplicarTipado(tabela, alt, origem, eu)
    }

    private suspend fun <T : Any> aplicarTipado(t: TabelaSincronizada<T>, alt: AlteracaoNoLote, origem: String, eu: String): Boolean {
        val novo = json.decodeFromJsonElement(t.serializador, alt.registro)
        val local = t.buscar(dao, t.id(novo))
        if (local != null) {
            if (local == novo) return false
            val la = t.atualizadoEm(local)
            val na = t.atualizadoEm(novo)
            val origemLocal = estado.origemDaUltimaAlteracao(t.entidade, t.id(novo)) ?: eu
            if (!(na > la || (na == la && origem >= origemLocal))) return false
        }
        t.gravar(dao, novo)
        banco.auditoriaDao().inserir(
            AuditoriaEntidade(
                id = relogio.novoId(), grupoId = alt.grupoId, quando = alt.atualizadoEm, operacao = alt.operacao,
                entidade = t.entidade, entidadeId = t.id(novo), resumo = alt.resumo,
                antes = local?.let { json.encodeToString(t.serializador, it) }, depois = json.encodeToString(t.serializador, novo),
                origemDispositivoId = origem,
            ),
        )
        (relogio as? RelogioDaSincronizacao)?.viu(t.atualizadoEm(novo))
        return true
    }

    /**
     * v0.13: grava `lotes/<este aparelho>/presenca.json` quando algo mudou (lote enviado ou aplicado,
     * outra base) ou a cada [PRESENCA_MS]. Na pasta deste aparelho, nunca no lugar de um lote.
     */
    private suspend fun gravarPresenca() {
        val e = estado.buscar() ?: return
        val agora = relogio.agora()
        val nova = Presenca(
            dispositivoId = e.dispositivoId, baseId = e.baseId, versaoBanco = NkPayBanco.VERSAO, ultimoContato = agora,
            ultimoSeqEnviado = e.ultimoSeqEnviado, aplicados = estado.dispositivos().associate { it.dispositivoId to it.ultimoSeqAplicado },
        )
        val antes = presencaGravada
        if (antes != null && antes.copy(ultimoContato = agora) == nova && agora - antes.ultimoContato < PRESENCA_MS) return
        pasta.gravar("$LOTES/${e.dispositivoId}/$PRESENCA", json.encodeToString(Presenca.serializer(), nova).toByteArray())
        presencaGravada = nova
    }

    /** Contas próprias, de benefício ou caixinhas com saldo negativo (o dado de fora nunca é recusado). */
    private suspend fun avisosDeSaldo(): List<AvisoDeSaldo> {
        val f = banco.carregarVisoes(relogio).financeira
        return f.contas.filter { it.natureza in NATUREZAS_COM_SALDO }.mapNotNull { c ->
            f.saldo(c.id).takeIf { it < 0 }?.let { AvisoDeSaldo(c.id, c.nome, it) }
        }
    }

    private fun atualizadoEmDe(entidade: String, registro: JsonElement): Long {
        val t = TabelasSincronizadas.da(entidade)!!
        return atualizadoEmTipado(t, registro)
    }

    private fun <T : Any> atualizadoEmTipado(t: TabelaSincronizada<T>, registro: JsonElement): Long =
        t.atualizadoEm(json.decodeFromJsonElement(t.serializador, registro))

    companion object {
        const val BASE = "base"
        const val LOTES = "lotes"
        const val LEIA_ME = "LEIA-ME.txt"
        /** v0.13: a presença de cada aparelho, dentro da pasta de lotes dele. */
        const val PRESENCA = "presenca.json"
        /** Sem nada novo, a presença é regravada no máximo a cada 10 minutos (para não ocupar o Drive). */
        const val PRESENCA_MS = 10 * 60_000L
        /** Uma sincronização por vez no processo (a do app e a do WorkManager não se cruzam). */
        private val trava = Mutex()
        private val NATUREZAS_COM_SALDO = setOf(Natureza.PROPRIO, Natureza.BENEFICIO, Natureza.CAIXINHA)
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

        fun caminhoDoLote(dispositivoId: String, seq: Long) = "$LOTES/$dispositivoId/lote-${seq.toString().padStart(6, '0')}.json"

        private val NOME_DO_LOTE = Regex("""lote-(\d+)\.json""")

        /** "lote-000009.json" → 9; outro nome (temporário, LEIA-ME) → null. */
        fun seqDoNome(nome: String): Long? = NOME_DO_LOTE.matchEntire(nome)?.groupValues?.get(1)?.toLongOrNull()

        /** "celular-1a2b" → "celular", "pc-b67d" → "PC". */
        fun nomeDoAparelho(dispositivoId: String) = if (dispositivoId.startsWith("pc")) "PC" else if (dispositivoId.startsWith("celular")) "celular" else dispositivoId

        /** v0.11.3: o Drive deste aparelho mostra um lote mais novo do outro, mas ainda não entregou o anterior. */
        fun faltamArquivos(outro: String, eu: String) =
            "Faltam arquivos do ${nomeDoAparelho(outro)}; o Drive do ${nomeDoAparelho(eu)} ainda não os entregou."

        fun lerAvisos(e: SincronizacaoEntidade?): List<AvisoDeSaldo> =
            e?.avisos?.let { runCatching { json.decodeFromString(ListSerializer(AvisoDeSaldo.serializer()), it) }.getOrNull() }.orEmpty()

        /**
         * A base mais nova e completa da pasta (ficha + `.nkote` com o SHA-256 conferido), ou null.
         * Uma base com ficha ilegível, sem o arquivo ou com o arquivo incompleto é ignorada.
         */
        suspend fun baseMaisRecente(pasta: PastaDeSincronizacao): Pair<InfoDaBase, ByteArray>? {
            for (info in fichas(pasta).sortedByDescending { it.criadoEm }) {
                val bytes = pasta.ler("$BASE/${info.arquivo}") ?: continue
                if (sha256(bytes) == info.sha256) return info to bytes
            }
            return null
        }

        /** As fichas legíveis da pasta base/ (sem conferir os `.nkote`). */
        suspend fun fichas(pasta: PastaDeSincronizacao): List<InfoDaBase> =
            pasta.listar(BASE).filter { it.endsWith(".json") }.mapNotNull { nome ->
                pasta.ler("$BASE/$nome")?.let { runCatching { json.decodeFromString(InfoDaBase.serializer(), it.toString(Charsets.UTF_8)) }.getOrNull() }
            }

        private fun carimbo(millis: Long) = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss").format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
        private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
