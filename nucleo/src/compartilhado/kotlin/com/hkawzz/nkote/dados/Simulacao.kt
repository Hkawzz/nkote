package com.hkawzz.nkote.dados

import kotlinx.serialization.Serializable
import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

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

/** v1.0.0 (item 7): tudo o que "Encerrar a simulação" mostra. */
data class ResumoDaSimulacao(
    val antes: NumerosDaSimulacao,
    val depois: NumerosDaSimulacao,
    /** O que foi feito, na ordem. */
    val feitos: List<FeitoNaSimulacao>,
    val cartoes: List<CartaoNaSimulacao>,
    /** Os registros mexidos (para o conflito item por item). */
    val itens: List<ItemDaSimulacao>,
)

/** Uma coisa feita na simulação: "Compra “Notebook” em 10 parcelas", R$ 3.000,00, 20/12. */
data class FeitoNaSimulacao(val texto: String, val valor: Long?, val data: LocalDate)

/** Um cartão ou crediário mexido na simulação. null = ele não existe daquele lado. */
data class CartaoNaSimulacao(val id: String, val nome: String, val faltaNoApp: Long?, val faltaNaSimulacao: Long?)

private val ORDEM_DO_PRINCIPAL = listOf(
    Auditor.COMPRA, Auditor.EMPRESTIMO, Auditor.MOVIMENTACAO, Auditor.PAGAMENTO, Auditor.PAGAMENTO_FATURA,
    Auditor.CONTA_FIXA, Auditor.OBRIGACAO, Auditor.OBJETIVO, Auditor.CONTA, Auditor.CATEGORIA,
)

private fun texto(o: JsonObject, chave: String) = (o[chave] as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun valorDe(o: JsonObject): Long? =
    listOf("valorCentavos", "valorTotalCentavos", "valorOriginalCentavos", "valorAplicadoCentavos", "valorPrevistoCentavos", "valorPadraoCentavos", "saldoInicialCentavos")
        .firstNotNullOfOrNull { (o[it] as? JsonPrimitive)?.longOrNull }

/** Uma linha legível de um registro: o nome ou a descrição, o valor e se está excluído. */
fun descreverRegistro(r: JsonElement?): String {
    val o = r as? JsonObject ?: return "não existe"
    val excluido = o["excluidoEm"].let { it != null && it !is JsonNull }
    return buildString {
        append(texto(o, "nome") ?: texto(o, "descricao") ?: "sem nome")
        valorDe(o)?.let { append(" · ").append(Dinheiro.formatar(it)) }
        if (excluido) append(" (excluído)")
    }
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
            // v1.0.0: uma vez só. A primeira linha do registro desta simulação só existe se ela já entrou
            // (clique duplo, ou o app fechou logo depois de gravar e a simulação voltou aberta).
            if (jaAplicada(ficha)) return@withTransaction
            for (alt in lote.alteracoes) {
                if (ItemDaSimulacao.chave(alt.tabela, alt.id) in ficarComOApp) continue
                val t = TabelasSincronizadas.da(alt.tabela) ?: continue
                if (gravar(t, alt, idNoRegistro(ficha, gravados))) gravados++
            }
        }
        return gravados
    }

    /** As mudanças desta simulação já entraram no app? */
    suspend fun jaAplicada(ficha: FichaDaSimulacao): Boolean = real.auditoriaDao().buscar(idNoRegistro(ficha, 0)) != null

    private fun idNoRegistro(ficha: FichaDaSimulacao, n: Int) = "simulacao-${ficha.criadaEm}-$n"

    /** v1.0.0 (item 7): o resumo de "Encerrar a simulação", igual no celular e no PC. */
    suspend fun resumo(ficha: FichaDaSimulacao): ResumoDaSimulacao {
        val linhas = linhas(ficha.posicaoInicial)
        val vr = real.carregarVisoes(relogio)
        val vs = simulacao.carregarVisoes(relogio)
        fun numeros(v: Visoes) = NumerosDaSimulacao(v.financeira.resumo.disponivel, v.financeira.resumo.dinheiroProprio, v.financeira.movimentacoes.size)
        return ResumoDaSimulacao(numeros(vr), numeros(vs), feitos(linhas), cartoesMexidos(linhas, vr, vs), itens(ficha))
    }

    /**
     * Uma linha por coisa feita: a compra (e não as 12 parcelas dela), o pagamento, a conta criada.
     * O que foi criado e desfeito dentro da simulação não aparece; o editado aparece como ficou.
     */
    private fun feitos(linhas: List<AuditoriaEntidade>): List<FeitoNaSimulacao> {
        val porRegistro = linhas.groupBy { it.entidade to it.entidadeId }
        val vistos = mutableSetOf<Pair<String, String>>()
        return linhas.groupBy { it.grupoId }.values.mapNotNull { grupo ->
            val tipo = ORDEM_DO_PRINCIPAL.firstOrNull { t -> grupo.any { it.entidade == t } } ?: grupo.first().entidade
            val doTipo = grupo.filter { it.entidade == tipo }
            val principal = doTipo.maxBy { a -> valorDe(json.parseToJsonElement(a.depois!!).jsonObject) ?: 0 }
            val chave = principal.entidade to principal.entidadeId
            if (!vistos.add(chave)) return@mapNotNull null
            val historia = porRegistro.getValue(chave)
            val criado = historia.first().antes == null
            val final = json.parseToJsonElement(historia.last().depois!!).jsonObject
            val excluido = final["excluidoEm"].let { it != null && it !is JsonNull }
            if (criado && excluido) return@mapNotNull null
            val nome = texto(final, "descricao") ?: texto(final, "nome")
            val base = when {
                nome == null -> historia.last().resumo
                tipo == Auditor.MOVIMENTACAO -> "${TipoMovimentacao.valueOf(texto(final, "tipo")!!).rotulo} “$nome”"
                tipo == Auditor.COMPRA -> "Compra “$nome”" + ((final["totalParcelas"] as? JsonPrimitive)?.longOrNull?.takeIf { it > 1 }?.let { " em $it parcelas" } ?: "")
                tipo == Auditor.EMPRESTIMO -> "Empréstimo “$nome”"
                tipo == Auditor.CONTA -> "Conta “$nome”"
                tipo == Auditor.CONTA_FIXA -> "Conta fixa “$nome”"
                tipo == Auditor.OBRIGACAO -> "Conta a pagar “$nome”"
                tipo == Auditor.CATEGORIA -> "Categoria “$nome”"
                tipo == Auditor.OBJETIVO -> "Objetivo “$nome”"
                else -> historia.last().resumo
            }
            val mais = doTipo.map { it.entidadeId }.distinct().size - 1
            val texto = base + (if (mais > 0 && tipo == Auditor.OBRIGACAO) " e mais $mais" else "") + when {
                criado -> ""
                excluido -> " · exclusão"
                else -> " · edição"
            }
            val data = listOf("data", "dataCompra", "dataContratacao", "vencimento").firstNotNullOfOrNull { c -> texto(final, c)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
                ?: Instant.ofEpochMilli(principal.quando).atZone(ZoneId.systemDefault()).toLocalDate()
            FeitoNaSimulacao(texto, valorDe(final), data)
        }
    }

    /** Os cartões e crediários em que algo mudou, com o "Falta pagar" (o mesmo da tela do cartão) no app e na simulação. */
    private suspend fun cartoesMexidos(linhas: List<AuditoriaEntidade>, noApp: Visoes, naSimulacao: Visoes): List<CartaoNaSimulacao> {
        val ids = mutableSetOf<String>()
        for (a in linhas) for (texto in listOfNotNull(a.antes, a.depois)) {
            val r = json.parseToJsonElement(texto).jsonObject
            if (a.entidade == Auditor.CONTA) ids += a.entidadeId
            for (campo in listOf("contaCreditoId", "contaId", "contaDestinoId")) texto(r, campo)?.let { ids += it }
            // Um ajuste ou pagamento só aponta para a parcela: o cartão vem dela.
            texto(r, "obrigacaoId")?.let { o -> simulacao.sincronizacaoDao().obrigacao(o)?.contaCreditoId?.let { ids += it } }
        }
        fun falta(v: Visoes, id: String): Long? =
            v.credito.contasDeCredito.firstOrNull { it.id == id }?.let { v.credito.devido(id) + v.credito.jurosAPagar(id, relogio.hoje()) }
        val nomes = (noApp.credito.contasDeCredito + naSimulacao.credito.contasDeCredito).associate { it.id to it.nome }
        return nomes.filterKeys { it in ids }.map { (id, nome) -> CartaoNaSimulacao(id, nome, falta(noApp, id), falta(naSimulacao, id)) }
    }

    private suspend fun <T : Any> gravar(t: TabelaSincronizada<T>, alt: AlteracaoNoLote, idNoRegistro: String): Boolean {
        val dao = real.sincronizacaoDao()
        val agora = relogio.agora()
        val registro = JsonObject(alt.registro.jsonObject + ("atualizadoEm" to JsonPrimitive(agora)))
        val novo = json.decodeFromJsonElement(t.serializador, registro)
        val antes = t.buscar(dao, t.id(novo))
        t.gravar(dao, novo)
        real.auditoriaDao().inserir(
            AuditoriaEntidade(
                id = idNoRegistro, grupoId = alt.grupoId, quando = agora, operacao = alt.operacao,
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
