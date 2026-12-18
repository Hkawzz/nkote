package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Dinheiro
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import java.util.UUID

// v0.13 (item 6, ADR 0051): a conferência do backup. Junto de cada backup automático vai uma
// ficha (.json) com os números do app naquele momento. "Conferir" abre o backup numa cópia
// temporária, calcula os mesmos números e compara com a ficha. Sem ficha (backups antigos ou
// manuais), só dá para ver que o arquivo abre: "conferido parcialmente".

/** Uma linha da ficha: uma conta, caixinha ou cartão, com o seu número. */
@Serializable
data class LinhaDaFicha(val id: String, val nome: String, val valor: Long)

/** Os números do app no instante do backup. Nada de movimentação, só totais. */
@Serializable
data class FichaDoBackup(
    val formato: Int = 1,
    val arquivo: String,
    val criadoEm: Long,
    /** A data do app naquele instante (os juros a pagar dependem dela). */
    val hoje: String,
    val saldoTotal: Long,
    val disponivel: Long,
    val movimentacoes: Int,
    /** Saldo de cada conta (sem os cartões). */
    val contas: List<LinhaDaFicha>,
    /** Guardado de cada caixinha. */
    val caixinhas: List<LinhaDaFicha>,
    /** "Falta pagar" de cada cartão ou crediário (devido + juros a pagar). */
    val cartoes: List<LinhaDaFicha>,
) {
    companion object {
        val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

        /** nkote-auto-2026-12-16-030000.nkote → nkote-auto-2026-12-16-030000.json */
        fun nomeDaFicha(backup: String) = backup.removeSuffix(BackupServico.EXTENSAO) + ".json"
    }
}

/** Monta a ficha a partir do banco (o de verdade, logo depois de gravar o backup). */
suspend fun fichaDoBanco(banco: NkPayBanco, relogio: Relogio, arquivo: String): FichaDoBackup {
    val v = banco.carregarVisoes(relogio)
    val f = v.financeira
    val hoje = relogio.hoje()
    val cartoes = v.credito.contasDeCredito
    val idsDosCartoes = cartoes.map { it.id }.toSet()
    return FichaDoBackup(
        arquivo = arquivo,
        criadoEm = relogio.agora(),
        hoje = hoje.toString(),
        saldoTotal = f.resumo.dinheiroProprio,
        disponivel = f.resumo.disponivel,
        movimentacoes = f.movimentacoes.size,
        contas = f.contas.filter { it.id !in idsDosCartoes }.map { LinhaDaFicha(it.id, it.nome, f.saldo(it.id)) },
        caixinhas = f.objetivos.objetivos.map { LinhaDaFicha(it.id, it.nome, f.objetivos.guardado(it.id)) },
        cartoes = cartoes.map { LinhaDaFicha(it.id, it.nome, v.credito.devido(it.id) + v.credito.jurosAPagar(it.id, hoje)) },
    )
}

/** O resultado de uma conferência (guardado pelo app para mostrar na tela do backup). */
@Serializable
data class ResultadoDaConferencia(
    val arquivo: String,
    /** Quando o backup foi feito (da ficha ou do nome do arquivo); null se não deu para saber. */
    val dataDoBackup: Long?,
    val conferidoEm: Long,
    val situacao: Situacao,
    /** As diferenças encontradas, ou o motivo de não abrir. */
    val detalhes: List<String> = emptyList(),
) {
    enum class Situacao { CONFERIDO, PARCIAL, DIVERGENTE, NAO_ABRE, SEM_BACKUP }

    /** Vermelho na tela: o backup não serve como está. */
    val problema: Boolean get() = situacao == Situacao.DIVERGENTE || situacao == Situacao.NAO_ABRE

    val texto: String
        get() {
            val de = dataDoBackup?.let { "Backup de " + SimpleDateFormat("dd/MM", Locale.ROOT).format(Date(it)) } ?: "Backup $arquivo"
            return when (situacao) {
                Situacao.CONFERIDO -> "$de conferido ✓"
                Situacao.PARCIAL -> "$de conferido parcialmente: ele abre, mas não tem a ficha para comparar os saldos"
                Situacao.DIVERGENTE -> "$de não bate com o app"
                Situacao.NAO_ABRE -> "$de não abre"
                Situacao.SEM_BACKUP -> "Nenhum backup para conferir na pasta"
            }
        }

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

class ConferenciaDeBackup(
    private val relogio: Relogio,
    /** Um banco vazio e descartável (em memória), fechado no fim. */
    private val bancoTemporario: () -> NkPayBanco,
    private val pastaDeTrabalho: File,
) {
    companion object {
        /** Conferência automática: uma vez por semana. */
        const val SEMANA_MS = 7L * 24 * 60 * 60 * 1000

        fun precisaConferir(ultima: Long?, agora: Long) = ultima == null || agora - ultima >= SEMANA_MS

        private val dataNoNome = Regex("(\\d{4}-\\d{2}-\\d{2}-\\d{6})")

        /** A data de um backup pelo nome (nkote-auto-2026-12-16-030000.nkote), se tiver. */
        fun dataPeloNome(nome: String): Long? = dataNoNome.find(nome)?.value?.let {
            runCatching { SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.ROOT).parse(it)?.time }.getOrNull()
        }
    }

    /**
     * Confere o backup mais novo da [pasta]: o automático mais novo; se não há nenhum, o .nkote
     * mais novo pelo nome. Nunca lança.
     */
    suspend fun conferirOMaisNovo(pasta: PastaDeBackup): ResultadoDaConferencia {
        val todos = runCatching { pasta.listar() }.getOrElse {
            return ResultadoDaConferencia("", null, relogio.agora(), ResultadoDaConferencia.Situacao.NAO_ABRE, listOf("Não foi possível abrir a pasta do backup (${it.message ?: it.javaClass.simpleName})."))
        }
        val backups = todos.filter { it.nome.endsWith(BackupServico.EXTENSAO) }
        val alvo = backups.filter { it.nome.startsWith(BackupAutomaticoServico.PREFIXO) }.maxByOrNull { it.nome }
            ?: backups.maxByOrNull { dataPeloNome(it.nome) ?: 0L }
            ?: return ResultadoDaConferencia("", null, relogio.agora(), ResultadoDaConferencia.Situacao.SEM_BACKUP)
        val bytes = runCatching { pasta.ler(alvo) }.getOrElse {
            return ResultadoDaConferencia(alvo.nome, dataPeloNome(alvo.nome), relogio.agora(), ResultadoDaConferencia.Situacao.NAO_ABRE, listOf("Não foi possível ler o arquivo (${it.message ?: it.javaClass.simpleName})."))
        }
        val ficha = todos.firstOrNull { it.nome == FichaDoBackup.nomeDaFicha(alvo.nome) }?.let { a ->
            runCatching { FichaDoBackup.json.decodeFromString(FichaDoBackup.serializer(), pasta.ler(a).decodeToString()) }.getOrNull()
        }
        return conferir(alvo.nome, bytes, ficha)
    }

    /** Abre [bytes] numa cópia temporária e compara com a [ficha] (se houver). Nunca lança. */
    suspend fun conferir(nome: String, bytes: ByteArray, ficha: FichaDoBackup?): ResultadoDaConferencia {
        val data = ficha?.criadoEm ?: dataPeloNome(nome)
        val agora = relogio.agora()
        val banco = bancoTemporario()
        val copias = File(pastaDeTrabalho, "conferir-copias")
        try {
            // Os números são calculados como no instante do backup (a data entra nos juros a pagar).
            val relogioDoBackup = object : Relogio {
                override fun agora() = ficha?.criadoEm ?: agora
                override fun hoje(): LocalDate = ficha?.hoje?.let { LocalDate.parse(it) } ?: relogio.hoje()
                override fun novoId() = UUID.randomUUID().toString()
            }
            val servico = BackupServico(banco, relogioDoBackup, "conferir", copias, RegistroDeBackupEmMemoria())
            try {
                servico.restaurar(servico.ler(bytes.inputStream()))
            } catch (e: Exception) {
                return ResultadoDaConferencia(nome, data, agora, ResultadoDaConferencia.Situacao.NAO_ABRE, listOf(e.message ?: e.javaClass.simpleName))
            }
            if (ficha == null) return ResultadoDaConferencia(nome, data, agora, ResultadoDaConferencia.Situacao.PARCIAL)
            val agoraNoBackup = fichaDoBanco(banco, relogioDoBackup, nome)
            val diferencas = diferencas(ficha, agoraNoBackup)
            return ResultadoDaConferencia(nome, data, agora, if (diferencas.isEmpty()) ResultadoDaConferencia.Situacao.CONFERIDO else ResultadoDaConferencia.Situacao.DIVERGENTE, diferencas)
        } finally {
            runCatching { banco.close() }
            copias.deleteRecursively()
        }
    }
}

/** O que a ficha diz × o que o backup tem, em frases curtas. */
fun diferencas(esperado: FichaDoBackup, noBackup: FichaDoBackup): List<String> {
    val d = mutableListOf<String>()
    fun valor(rotulo: String, a: Long, b: Long) { if (a != b) d += "$rotulo: no app era ${Dinheiro.formatar(a)}, no backup é ${Dinheiro.formatar(b)}" }
    valor("Saldo total", esperado.saldoTotal, noBackup.saldoTotal)
    valor("Disponível", esperado.disponivel, noBackup.disponivel)
    if (esperado.movimentacoes != noBackup.movimentacoes) d += "Movimentações: no app eram ${esperado.movimentacoes}, no backup são ${noBackup.movimentacoes}"
    fun linhas(tipo: String, rotulo: String, a: List<LinhaDaFicha>, b: List<LinhaDaFicha>) {
        val doBackup = b.associateBy { it.id }
        for (l in a) {
            val x = doBackup[l.id]
            if (x == null) d += "$tipo “${l.nome}” não está no backup"
            else if (x.valor != l.valor) d += "$tipo “${l.nome}”: $rotulo no app era ${Dinheiro.formatar(l.valor)}, no backup é ${Dinheiro.formatar(x.valor)}"
        }
        val doApp = a.map { it.id }.toSet()
        for (l in b) if (l.id !in doApp) d += "$tipo “${l.nome}” está no backup, mas não estava no app"
    }
    linhas("Conta", "saldo", esperado.contas, noBackup.contas)
    linhas("Caixinha", "guardado", esperado.caixinhas, noBackup.caixinhas)
    linhas("Cartão", "falta pagar", esperado.cartoes, noBackup.cartoes)
    return d
}
