package com.hkawzz.nkote.dados

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

// v0.13 (item 5, ADR 0050): o modo simulação. O app copia os dados para um banco à parte
// (simulacao.db), o dono mexe à vontade e, ao salvar, SÓ as mudanças voltam para o app, no mesmo
// formato dos lotes da sincronização (Lote/AlteracaoNoLote), com o conflito decidido item por item.

/** A ficha da simulação aberta (fica ao lado do simulacao.db; a simulação sobrevive a fechar o app). */
@Serializable
data class FichaDaSimulacao(
    val formato: Int = 1,
    /** [ORIGEM_AGORA] ou [ORIGEM_BACKUP]. */
    val origem: String,
    val criadaEm: Long,
    /** A posição da auditoria do simulacao.db logo depois de copiar os dados: o que vem depois é "da simulação". */
    val posicaoInicial: Long,
    /** O nome do backup usado, quando [origem] é [ORIGEM_BACKUP]. */
    val backup: String? = null,
) {
    companion object {
        const val ORIGEM_AGORA = "agora"
        const val ORIGEM_BACKUP = "backup"
    }
}

/** Os números do "antes e depois" ao encerrar. */
data class NumerosDaSimulacao(val disponivel: Long, val saldoTotal: Long, val movimentacoes: Int)

suspend fun numerosDe(banco: NkPayBanco, relogio: Relogio): NumerosDaSimulacao {
    val f = banco.carregarVisoes(relogio).financeira
    return NumerosDaSimulacao(f.resumo.disponivel, f.resumo.dinheiroProprio, f.movimentacoes.size)
}

/** Um registro mexido na simulação. [conflito]: no app ele também mudou (ou é outro) desde o começo. */
data class ItemDaSimulacao(
    val tabela: String,
    val id: String,
    /** O resumo da última alteração feita na simulação, ex.: "Movimentação “Mercado” criada". */
    val resumo: String,
    val conflito: Boolean,
    /** O registro como está hoje no app (null se não existe lá). */
    val noApp: JsonElement?,
    /** O registro como ficou na simulação. */
    val naSimulacao: JsonElement,
) {
    val chave: String get() = chave(tabela, id)

    companion object {
        fun chave(tabela: String, id: String) = "$tabela/$id"
    }
}

/**
 * Leva as mudanças da simulação ([simulacao]) para o app ([real]). Nada aqui mexe na pasta da
 * sincronização: as mudanças entram no app como alterações locais (auditoria sem origem), e a
 * sincronização as manda ao PC como qualquer lançamento.
 */
class AplicadorDaSimulacao(
    private val real: NkPayBanco,
    private val simulacao: NkPayBanco,
    private val relogio: Relogio,
) {
    private val json = Sincronizador.json

    /** As auditorias da simulação, em ordem, que tocam tabelas sincronizadas. */
    private suspend fun linhas(posicaoInicial: Long): List<AuditoriaEntidade> {
        val dao = simulacao.sincronizacaoDao()
        val todas = mutableListOf<AuditoriaEntidade>()
        var desde = posicaoInicial
        while (true) {
            val parte = dao.auditoriaDesde(desde, 500)
            if (parte.isEmpty()) break
            todas += parte.map { it.registro }
            desde = parte.last().posicao
        }
        return todas.filter { it.depois != null && TabelasSincronizadas.da(it.entidade) != null }
    }

    /** As mudanças da simulação no formato de um lote (o mesmo da pasta), na ordem em que foram feitas. */
    suspend fun lote(ficha: FichaDaSimulacao): Lote {
        val alteracoes = linhas(ficha.posicaoInicial).map { a ->
            val registro = json.parseToJsonElement(a.depois!!)
            AlteracaoNoLote(a.entidade, a.entidadeId, atualizadoEm(a.entidade, registro), a.grupoId, a.operacao, a.resumo, registro)
        }
        return Lote(dispositivoId = "simulacao", baseId = "simulacao-${ficha.criadaEm}", seq = 1, versaoBanco = NkPayBanco.VERSAO, criadoEm = relogio.agora(), alteracoes = alteracoes)
    }

    /**
     * Um item por registro mexido. Há conflito quando o registro no app não é mais o que a simulação
     * tinha no começo (o app mudou depois, ou a simulação partiu de um backup antigo).
     */
    suspend fun itens(ficha: FichaDaSimulacao): List<ItemDaSimulacao> {
        val linhas = linhas(ficha.posicaoInicial)
        val porRegistro = linhas.groupBy { it.entidade to it.entidadeId }
        return porRegistro.map { (chave, lista) ->
            val (tabela, id) = chave
            val t = TabelasSincronizadas.da(tabela)!!
            val noComeco = lista.first().antes?.let { json.parseToJsonElement(it) }
            val noApp = registroNoApp(t, id)
            ItemDaSimulacao(
                tabela, id, lista.last().resumo,
                conflito = noApp != noComeco,
                noApp = noApp,
                naSimulacao = json.parseToJsonElement(lista.last().depois!!),
            )
        }
    }

    private suspend fun <T : Any> registroNoApp(t: TabelaSincronizada<T>, id: String): JsonElement? =
        t.buscar(real.sincronizacaoDao(), id)?.let { json.encodeToJsonElement(t.serializador, it) }

    /**
     * Grava no app, numa transação só, as mudanças da simulação, menos as dos registros em
     * [ficarComOApp] (chaves de [ItemDaSimulacao.chave]). Cada registro gravado recebe o
     * atualizadoEm de agora (para vencer no PC também) e uma auditoria local. @return quantos gravou.
     */
    suspend fun aplicar(ficha: FichaDaSimulacao, ficarComOApp: Set<String> = emptySet()): Int {
        val lote = lote(ficha)
        var gravados = 0
        real.withTransaction {
            for (alt in lote.alteracoes) {
                if (ItemDaSimulacao.chave(alt.tabela, alt.id) in ficarComOApp) continue
                val t = TabelasSincronizadas.da(alt.tabela) ?: continue
                if (gravar(t, alt)) gravados++
            }
        }
        return gravados
    }

    private suspend fun <T : Any> gravar(t: TabelaSincronizada<T>, alt: AlteracaoNoLote): Boolean {
        val dao = real.sincronizacaoDao()
        val agora = relogio.agora()
        val registro = JsonObject(alt.registro.jsonObject + ("atualizadoEm" to JsonPrimitive(agora)))
        val novo = json.decodeFromJsonElement(t.serializador, registro)
        val antes = t.buscar(dao, t.id(novo))
        t.gravar(dao, novo)
        real.auditoriaDao().inserir(
            AuditoriaEntidade(
                id = relogio.novoId(), grupoId = alt.grupoId, quando = agora, operacao = alt.operacao,
                entidade = t.entidade, entidadeId = t.id(novo), resumo = "${alt.resumo} (da simulação)",
                antes = antes?.let { json.encodeToString(t.serializador, it) }, depois = json.encodeToString(t.serializador, novo),
            ),
        )
        return true
    }

    private fun atualizadoEm(entidade: String, registro: JsonElement): Long = atualizadoEmTipado(TabelasSincronizadas.da(entidade)!!, registro)

    private fun <T : Any> atualizadoEmTipado(t: TabelaSincronizada<T>, registro: JsonElement): Long =
        t.atualizadoEm(json.decodeFromJsonElement(t.serializador, registro))
}
