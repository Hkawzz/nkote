package com.hkawzz.nkote.dados

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

// =====================================================================================
// v0.13 (ADR 0047): ligar a sincronização em qualquer ordem.
//
// Antes, só o celular publicava a base e o PC nascia dela. Agora os dois funcionam sozinhos e
// qualquer um liga primeiro:
//   pasta vazia                       → este aparelho publica a base;
//   este aparelho sem dados           → importa a base (e os lotes) da pasta, sem perguntar;
//   os dados daqui já são os da pasta → entra sem perguntar (ex.: desligou e ligou de novo);
//   dados diferentes                  → conflito: o dono escolhe um lado ou "começar do zero".
// Não existe "juntar os dois" (decisão do dono, 17/12/2026).
// =====================================================================================

/** O resumo de um lado, para a tela de conflito e para a presença. */
@Serializable
data class ResumoDosDados(
    /** Quem tem esses dados (ex.: "celular-1a2b3c4d"); vazio = este aparelho antes de ligar. */
    val aparelho: String,
    /** O maior atualizadoEm das tabelas sincronizadas (null = nada além do padrão). */
    val ultimaAlteracao: Long?,
    /** Movimentações válidas (sem as excluídas). */
    val movimentacoes: Int,
    /** O "Saldo total" da Início (dinheiro próprio, sem benefícios). */
    val saldoTotal: Long,
)

/** O que fazer ao ligar a sincronização, conforme a pasta e este aparelho. */
sealed interface AoLigar {
    /** Ninguém publicou nada: este aparelho publica a base. */
    data object PastaVazia : AoLigar

    /** Este aparelho não tem dados: importa a base da pasta sem perguntar. */
    data class Importar(val info: InfoDaBase, val bytes: ByteArray) : AoLigar

    /** Os dados daqui são iguais aos da pasta (base + lotes): só entra, sem importar nada. */
    data class JaIguais(val info: InfoDaBase) : AoLigar

    /** Os dois têm dados diferentes: o dono escolhe. */
    data class Conflito(val info: InfoDaBase, val bytes: ByteArray, val daqui: ResumoDosDados, val daPasta: ResumoDosDados) : AoLigar
}

/** A pasta tem uma base, mas ela ainda não chegou inteira pelo Drive: tente de novo daqui a pouco. */
class BaseIncompleta : Exception("A base da pasta ainda não chegou inteira pelo Drive. Espere alguns minutos e tente de novo.")

/** Por que uma base foi publicada (vai na ficha; o outro aparelho mostra a faixa certa). */
object MotivoDaBase {
    /** O primeiro aparelho ligou numa pasta vazia (ou a ficha é de antes da v0.13). */
    const val LIGAR = "ligar"
    /** Conflito resolvido: "ficar com os dados deste aparelho". */
    const val ESCOLHA = "escolha"
    /** Conflito resolvido: "começar do zero nos dois". */
    const val ZERO = "zero"
}

/**
 * "antes-da-escolha-2026-12-17-194012.nkote": a cópia completa que o aparelho que vai perder os dados
 * guarda ANTES de qualquer escolha do conflito, ao lado dos backups automáticos (ADR 0047).
 */
fun nomeAntesDaEscolha(agora: Long): String =
    "antes-da-escolha-" + java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
        .format(java.time.Instant.ofEpochMilli(agora).atZone(java.time.ZoneId.systemDefault())) + BackupServico.EXTENSAO

/** O que há no banco, para a tabela de ligar e para a tela de conflito. */
object ConteudoDoBanco {
    /**
     * "Sem dados" = nenhuma linha (nem excluída) nas tabelas sincronizadas, além das categorias
     * que o próprio app cria ao abrir (as sugeridas e as do sistema), sem nenhuma excluída.
     * Na dúvida conta como "com dados": o pior caso vira uma pergunta, nunca uma perda.
     */
    suspend fun temDados(banco: NkPayBanco): Boolean {
        val dao = banco.sincronizacaoDao()
        for (t in TabelasSincronizadas.todas) {
            if (t.entidade == Auditor.CATEGORIA) continue
            if (t.listar(dao).isNotEmpty()) return true
        }
        val padrao = CategoriaRepositorio.SUGESTOES.toSet()
        return dao.categorias().any { it.excluidoEm != null || (it.codigoSistema == null && it.nome !in padrao) }
    }

    suspend fun resumo(banco: NkPayBanco, relogio: Relogio, aparelho: String): ResumoDosDados {
        val f = banco.carregarVisoes(relogio).financeira
        return ResumoDosDados(
            aparelho = aparelho,
            ultimaAlteracao = if (temDados(banco)) banco.sincronizacaoDao().maiorAtualizadoEm() else null,
            movimentacoes = f.movimentacoes.size,
            saldoTotal = f.resumo.dinheiroProprio,
        )
    }

    /** As 14 tabelas sincronizadas têm exatamente as mesmas linhas nos dois bancos. */
    suspend fun mesmosDados(a: NkPayBanco, b: NkPayBanco): Boolean =
        TabelasSincronizadas.todas.all { mesmaTabela(it, a, b) }

    private suspend fun <T : Any> mesmaTabela(t: TabelaSincronizada<T>, a: NkPayBanco, b: NkPayBanco): Boolean =
        t.listar(a.sincronizacaoDao()).sortedBy(t.id) == t.listar(b.sincronizacaoDao()).sortedBy(t.id)
}

/**
 * v0.13 (item 3.4): cada aparelho grava na PRÓPRIA pasta de lotes um `presenca.json` com o último
 * contato e até onde aplicou os lotes de cada outro aparelho. O outro lê para o selo ("Enviado · o PC
 * ainda não buscou", "PC sem buscar desde…"). Nunca é um lote: o nome não é `lote-N.json`.
 */
@Serializable
data class Presenca(
    val formato: Int = 1,
    val dispositivoId: String,
    val baseId: String,
    val versaoBanco: Int,
    /** Quando este aparelho sincronizou pela última vez (gravado no máximo a cada [Sincronizador.PRESENCA_MS], ou quando algo muda). */
    val ultimoContato: Long,
    /** O último lote que este aparelho gravou. */
    val ultimoSeqEnviado: Long,
    /** Até que lote de cada outro aparelho este já aplicou. */
    val aplicados: Map<String, Long> = emptyMap(),
)

/** Onde cada aparelho guarda as presenças que leu dos outros (o selo lê daqui, mesmo depois de reabrir). */
interface GuardaDePresencas {
    fun salvar(presencas: List<Presenca>)
    fun ler(): List<Presenca>
}

class PresencasEmMemoria : GuardaDePresencas {
    @Volatile private var atuais: List<Presenca> = emptyList()
    override fun salvar(presencas: List<Presenca>) { atuais = presencas }
    override fun ler() = atuais
}

/** Num arquivo do aparelho (não vai para a pasta comum nem para o backup). */
class ArquivoDePresencas(private val arquivo: File) : GuardaDePresencas {
    override fun salvar(presencas: List<Presenca>) {
        runCatching {
            arquivo.parentFile?.mkdirs()
            val tmp = File(arquivo.path + ".tmp")
            tmp.writeText(Sincronizador.json.encodeToString(ListSerializer(Presenca.serializer()), presencas))
            if (!tmp.renameTo(arquivo)) { arquivo.delete(); tmp.renameTo(arquivo) }
        }
    }

    override fun ler(): List<Presenca> = runCatching {
        Sincronizador.json.decodeFromString(ListSerializer(Presenca.serializer()), arquivo.readText())
    }.getOrDefault(emptyList())
}

/** Para espiar a pasta sem nenhum risco de gravar nela (a cópia temporária do "outro lado"). */
class PastaSomenteLeitura(private val pasta: PastaDeSincronizacao) : PastaDeSincronizacao {
    override suspend fun listar(caminho: String) = pasta.listar(caminho)
    override suspend fun ler(caminho: String) = pasta.ler(caminho)
    override suspend fun gravar(caminho: String, bytes: ByteArray) = error("somente leitura")
    override suspend fun comecarRodada() = pasta.comecarRodada()
}
