package com.hkawzz.nkote.dominio

import java.time.LocalDate
import java.time.YearMonth

// =====================================================================================
// Domínio de cartões e crediários (v0.4). Regras: regras-financeiras.md, seção 6B.
// Kotlin puro: nada aqui conhece o banco ou a interface. Nada é gravado: devido,
// faturas, restante e status são sempre calculados.
// =====================================================================================

object DatasDeCredito {

    private fun noMes(mes: YearMonth, dia: Int): LocalDate = mes.atDay(minOf(dia, mes.lengthOfMonth()))

    /**
     * 1ª parcela no cartão (regra 6B.3): a compra no dia do fechamento ou depois vai para
     * a fatura seguinte; vence no mesmo mês do fechamento se vencimento > fechamento,
     * senão no mês seguinte.
     */
    fun primeiroVencimentoCartao(dataCompra: LocalDate, diaFechamento: Int, diaVencimento: Int): LocalDate {
        val mesCompra = YearMonth.from(dataCompra)
        val fechamentoNoMes = noMes(mesCompra, diaFechamento)
        val mesFechamento = if (dataCompra < fechamentoNoMes) mesCompra else mesCompra.plusMonths(1)
        val mesVencimento = if (diaVencimento > diaFechamento) mesFechamento else mesFechamento.plusMonths(1)
        return noMes(mesVencimento, diaVencimento)
    }

    /** 1ª parcela no crediário: mês seguinte à compra, no dia de vencimento (ou no dia da compra). */
    fun primeiroVencimentoCrediario(dataCompra: LocalDate, diaVencimento: Int?): LocalDate =
        noMes(YearMonth.from(dataCompra).plusMonths(1), diaVencimento ?: dataCompra.dayOfMonth)

    /** Vencimentos de N parcelas, mês a mês, a partir da 1ª, mantendo o dia [dia] (ajustado ao fim do mês). */
    fun vencimentos(primeiro: LocalDate, n: Int, dia: Int = primeiro.dayOfMonth): List<LocalDate> =
        (0 until n).map { k -> noMes(YearMonth.from(primeiro).plusMonths(k.toLong()), dia) }

    /** total ÷ n em centavos, arredondado para baixo; a ÚLTIMA parcela absorve a diferença. */
    fun valoresDasParcelas(total: Long, n: Int): List<Long> {
        require(n >= 1)
        val base = total / n
        return List(n) { i -> if (i == n - 1) total - base * (n - 1) else base }
    }
}

/** Situação de uma parcela, já considerando a fatura (no cartão). */
data class SituacaoParcela(
    val situacao: SituacaoObrigacao,
    /** Quitada pelo restante da fatura, embora ela mesma ainda tenha restante. */
    val quitadaPelaFatura: Boolean,
    /** v0.6 (6B.8): a parte da compra nesta parcela (sem juros: o valor previsto). */
    val parteDaCompra: Long = situacao.obrigacao.valorPrevisto,
    /** v0.6: juros previstos desta parcela ainda não resolvidos (no máximo o restante dela). */
    val jurosPendentes: Long = 0,
) {
    val jurosPrevistos: Long get() = maxOf(0, situacao.obrigacao.valorPrevisto - parteDaCompra)
    val obrigacao get() = situacao.obrigacao
    val status: StatusObrigacao get() = if (quitadaPelaFatura) StatusObrigacao.QUITADA else situacao.status
    /** Restante que ainda conta (zero se a fatura já foi quitada). */
    val restante: Long get() = if (quitadaPelaFatura) 0 else maxOf(0, situacao.restante)
}

data class Fatura(
    val contaId: String,
    val mes: YearMonth,
    val vencimento: LocalDate?,
    val parcelas: List<SituacaoParcela>,
    /** Soma dos abatimentos gerais (pagamentos parciais sem escolher compras). */
    val abatimentosGerais: Long,
    val restante: Long,
    val status: StatusObrigacao,
    /** v0.6 (6B.8): juros do parcelamento ainda a pagar nesta fatura (cabem no restante). */
    val jurosPendentes: Long = 0,
) {
    /** v0.6: a parte do restante que é compra (o que conta no devido). */
    val restanteSemJuros: Long get() = restante - jurosPendentes
    val total: Long get() = parcelas.sumOf { it.situacao.obrigacao.valorPrevisto + it.situacao.acrescimos }
    val pago: Long get() = parcelas.sumOf { it.situacao.pago } + abatimentosGerais
    val emAberto: Boolean get() = restante > 0
}

/** Um pedaço da distribuição de um pagamento: fatura inteira (ligada às parcelas) ou abatimento geral. */
sealed interface ParteDoPagamento {
    val mes: YearMonth
    val valor: Long

    /** Fatura coberta por inteiro: [aplicacoes] = parcela → valor aplicado. */
    data class FaturaInteira(override val mes: YearMonth, val aplicacoes: List<Pair<String, Long>>) : ParteDoPagamento {
        override val valor: Long get() = aplicacoes.sumOf { it.second }
    }

    /** Fatura coberta em parte: abatimento geral. */
    data class AbatimentoGeral(override val mes: YearMonth, override val valor: Long) : ParteDoPagamento
}

data class DistribuicaoDoPagamento(val partes: List<ParteDoPagamento>, val excedente: Long)

/**
 * Foto de cartões e crediários, sempre atualizada (como a VisaoFinanceira).
 * Recebe as listas já sem os registros excluídos/inválidos.
 */
data class VisaoCredito(
    val contas: List<Conta>,
    val movimentacoes: List<Movimentacao>,
    val obrigacoes: List<Obrigacao>,
    val pagamentos: List<Pagamento>,
    val ajustes: List<AjusteObrigacao>,
    val pagamentosFatura: List<PagamentoFatura>,
    val compras: List<Compra>,
) {
    val contasDeCredito: List<Conta> by lazy { contas.filter { it.ehCredito } }
    private val saldos by lazy { Saldos.saldosPorConta(contasDeCredito, movimentacoes) }

    fun conta(id: String?): Conta? = id?.let { i -> contasDeCredito.firstOrNull { it.id == i } }

    /** Devido = −saldo da conta de crédito. */
    fun devido(contaId: String): Long = -(saldos[contaId] ?: 0)

    fun limiteDisponivel(contaId: String): Long? = conta(contaId)?.limite?.let { it - devido(contaId) }

    fun parcelasDa(contaId: String): List<Obrigacao> = obrigacoes.filter { it.contaCreditoId == contaId }
    fun comprasDa(contaId: String): List<Compra> = compras.filter { it.contaCreditoId == contaId }
    fun compra(id: String?): Compra? = id?.let { i -> compras.firstOrNull { it.id == i } }
    fun parcelasDaCompra(compraId: String): List<Obrigacao> = obrigacoes.filter { it.compraId == compraId }.sortedBy { it.numeroParcela }

    /** Faturas do cartão (ou "meses" do crediário), da mais antiga para a mais nova. */
    fun faturas(contaId: String, hoje: LocalDate): List<Fatura> {
        val ehCartao = conta(contaId)?.natureza == Natureza.CARTAO
        return parcelasDa(contaId).groupBy { it.mesReferencia!! }.toSortedMap().map { (mes, ps) ->
            val situacoes = ps.sortedWith(compareBy({ it.vencimento }, { it.numeroParcela })).map { Obrigacoes.situacao(it, pagamentos, ajustes, hoje) }
            val gerais = pagamentosFatura.filter { it.contaCreditoId == contaId && it.mesReferencia == mes }.sumOf { it.valor }
            val restante = situacoes.sumOf { maxOf(0, it.restante) } - gerais
            val quitadaPelaFatura = ehCartao && restante <= 0
            val parcelas = situacoes.map { s ->
                val quitadaAqui = quitadaPelaFatura && s.restante > 0
                val parte = parteDaCompra(s.obrigacao)
                val restanteDela = if (quitadaAqui) 0 else maxOf(0, s.restante)
                val pendentes = jurosSemPagar(s.obrigacao).coerceIn(0, restanteDela)
                SituacaoParcela(s, quitadaAqui, parte, pendentes)
            }
            val vencimento = situacoes.mapNotNull { it.obrigacao.vencimento }.maxOrNull()
            val status = when {
                restante <= 0 -> StatusObrigacao.QUITADA
                vencimento != null && vencimento < hoje -> StatusObrigacao.ATRASADA
                gerais > 0 || situacoes.any { it.pago > 0 } -> StatusObrigacao.PARCIAL
                else -> StatusObrigacao.PENDENTE
            }
            Fatura(contaId, mes, vencimento, parcelas, gerais, maxOf(0, restante), status, minOf(parcelas.sumOf { it.jurosPendentes }, maxOf(0, restante)))
        }
    }

    fun fatura(contaId: String, mes: YearMonth, hoje: LocalDate): Fatura? = faturas(contaId, hoje).firstOrNull { it.mes == mes }

    /** Situação de uma parcela, considerando a fatura dela. */
    fun situacaoDaParcela(obrigacaoId: String, hoje: LocalDate): SituacaoParcela? {
        val o = obrigacoes.firstOrNull { it.id == obrigacaoId } ?: return null
        return fatura(o.contaCreditoId!!, o.mesReferencia!!, hoje)?.parcelas?.firstOrNull { it.obrigacao.id == obrigacaoId }
    }

    /** Σ restante das faturas (cartão) ou parcelas (crediário) em aberto. */
    fun restanteEmAberto(contaId: String, hoje: LocalDate): Long = faturas(contaId, hoje).sumOf { it.restante }

    /** v0.6 (6B.8): Σ juros do parcelamento ainda a pagar (fora do devido). */
    fun jurosAPagar(contaId: String, hoje: LocalDate): Long = faturas(contaId, hoje).sumOf { it.jurosPendentes }

    /** Invariante das regras 6B.1 e 6B.8: Devido = Σ restante em aberto − juros a pagar. */
    fun invarianteFecha(contaId: String, hoje: LocalDate): Boolean = devido(contaId) == restanteEmAberto(contaId, hoje) - jurosAPagar(contaId, hoje)

    /** Total das compras anteriores ao app (para as Análises): o valor da despesa (o original). */
    fun totalComprasAnteriores(contaId: String): Long = comprasDa(contaId).filter { it.anteriorAoApp }.sumOf { it.valorOriginal }

    private val comprasPorId by lazy { compras.associateBy { it.id } }
    private val jurosResolvidos by lazy {
        ajustes.filter { it.natureza == NaturezaAjuste.JUROS_DO_PARCELAMENTO }.groupBy { it.obrigacaoId }.mapValues { (_, l) -> l.sumOf { it.valor } }
    }

    /**
     * v1.0.0 (ADR 0059): os juros que o desconto de cada parcela consumiu. Só o que passou dos juros
     * tem movimentação (o ajuste na conta de crédito); o resto do abatimento são juros.
     */
    private val jurosDescontados by lazy {
        val valorDaMov = movimentacoes.associate { it.id to it.valor }
        ajustes.filter { it.pagamentoId != null && (it.natureza == NaturezaAjuste.DESCONTO || it.natureza == NaturezaAjuste.OUTRO_ABATIMENTO) }
            .groupBy { it.obrigacaoId }.mapValues { (_, l) -> l.sumOf { a -> a.valor - (a.movimentacaoId?.let { valorDaMov[it] ?: a.valor } ?: 0) } }
    }

    /** O que cada parcela já teve quitado antes do app (pago ou descontado na antecipação). */
    private val resolvidoAntesDoApp by lazy {
        ajustes.filter { it.natureza == NaturezaAjuste.QUITADA_ANTES_DO_APP || it.natureza == NaturezaAjuste.DESCONTO_ANTES_DO_APP }
            .groupBy { it.obrigacaoId }.mapValues { (_, l) -> l.sumOf { it.valor } }
    }

    /**
     * Juros previstos da parcela que ainda não viraram despesa nem foram descontados. A parcela quitada
     * antes do app não tem nenhum: os juros dela foram pagos lá e, por regra, nunca viram despesa aqui.
     */
    private fun jurosSemPagar(o: Obrigacao): Long =
        if ((resolvidoAntesDoApp[o.id] ?: 0) >= o.valorPrevisto) 0
        else maxOf(0, o.valorPrevisto - parteDaCompra(o) - (jurosResolvidos[o.id] ?: 0) - (jurosDescontados[o.id] ?: 0))

    /**
     * v1.0.0 (ADR 0059): juros que ainda não foram pagos, mas não cabem no que falta: a parcela (ou a
     * fatura) já está coberta por pagamentos. Devolve mês → (parcela → juros). Numa conta que fecha é
     * sempre vazio; aparece ao desfazer um pagamento que levou os juros de uma parcela que continua
     * paga por outro.
     */
    fun jurosSemLugar(contaId: String, hoje: LocalDate): Map<YearMonth, Map<String, Long>> = faturas(contaId, hoje).associate { f ->
        var sobraDaFatura = f.parcelas.sumOf { it.jurosPendentes } - f.restante
        f.mes to f.parcelas.mapNotNull { p ->
            val daFatura = sobraDaFatura.coerceIn(0, p.jurosPendentes)
            sobraDaFatura -= daFatura
            (jurosSemPagar(p.obrigacao) - p.jurosPendentes + daFatura).takeIf { it > 0 }?.let { p.obrigacao.id to it }
        }.toMap()
    }.filterValues { it.isNotEmpty() }

    /** v0.6 (6B.8): a parte da compra numa parcela = original ÷ N, a última absorve os centavos. */
    fun parteDaCompra(o: Obrigacao): Long {
        val c = o.compraId?.let { comprasPorId[it] } ?: return o.valorPrevisto
        val k = o.numeroParcela ?: return o.valorPrevisto
        if (c.juros <= 0 || k !in 1..c.totalParcelas) return o.valorPrevisto
        return minOf(o.valorPrevisto, DatasDeCredito.valoresDasParcelas(c.valorOriginal, c.totalParcelas)[k - 1])
    }

    /** v0.6: juros ainda a pagar de uma compra. */
    fun jurosAPagarDaCompra(compraId: String, hoje: LocalDate): Long {
        val c = compra(compraId) ?: return 0
        return faturas(c.contaCreditoId, hoje).flatMap { it.parcelas }.filter { it.obrigacao.compraId == compraId }.sumOf { it.jurosPendentes }
    }

    /** v0.6: juros do parcelamento já resolvidos (pagos ou antes do app) de uma parcela. */
    fun jurosResolvidosDa(obrigacaoId: String): Long = jurosResolvidos[obrigacaoId] ?: 0

    /**
     * Distribui [valor] entre as faturas em aberto até [ateMes] (inclusive), da mais antiga
     * para a mais nova (regra 6B.4). Cada fatura coberta por inteiro é ligada às parcelas
     * (cada uma recebe até o seu restante); a última, coberta em parte, recebe um abatimento
     * geral. O que sobrar é o [DistribuicaoDoPagamento.excedente] (precisa de classificação).
     */
    fun distribuir(contaId: String, valor: Long, ateMes: YearMonth, hoje: LocalDate): DistribuicaoDoPagamento {
        var resto = valor
        val partes = mutableListOf<ParteDoPagamento>()
        for (f in faturas(contaId, hoje).filter { it.emAberto && it.mes <= ateMes }) {
            if (resto <= 0) break
            if (resto >= f.restante) {
                var aCobrir = f.restante
                val aplicacoes = mutableListOf<Pair<String, Long>>()
                for (p in f.parcelas) {
                    if (aCobrir <= 0) break
                    val r = maxOf(0, p.situacao.restante)
                    if (r <= 0) continue
                    val aplicado = minOf(r, aCobrir)
                    aplicacoes += p.obrigacao.id to aplicado
                    aCobrir -= aplicado
                }
                partes += ParteDoPagamento.FaturaInteira(f.mes, aplicacoes)
                resto -= f.restante
            } else {
                partes += ParteDoPagamento.AbatimentoGeral(f.mes, resto)
                resto = 0
            }
        }
        return DistribuicaoDoPagamento(partes, maxOf(0, resto))
    }

    companion object {
        /**
         * v0.6 (6B.8): juros do parcelamento que um pagamento de [aplicado] resolve numa parcela
         * (ou fatura) com [restante] e [jurosPendentes]: proporcionais; o que quita fecha os centavos.
         * Com [desconto], a parcela é quitada e o desconto consome primeiro os juros.
         */
        fun jurosDoPagamento(aplicado: Long, restante: Long, jurosPendentes: Long, desconto: Long = 0): Long = when {
            jurosPendentes <= 0 || restante <= 0 -> 0
            desconto > 0 -> jurosPendentes - minOf(desconto, jurosPendentes)
            aplicado <= 0 -> 0
            aplicado >= restante -> jurosPendentes
            else -> minOf(jurosPendentes, aplicado * jurosPendentes / restante)
        }

        val VAZIA = VisaoCredito(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
}
