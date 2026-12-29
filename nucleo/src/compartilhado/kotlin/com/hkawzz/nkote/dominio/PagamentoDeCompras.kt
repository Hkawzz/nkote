package com.hkawzz.nkote.dominio

import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth

// =====================================================================================
// v1.0.0 (itens 11 e 12, ADR 0058): pagar compras do cartão, de uma ou de várias faturas,
// com valor igual, menor ou maior que o esperado. Kotlin puro: a tela mostra o mesmo plano
// que o serviço grava.
// =====================================================================================

/** Uma compra (parcela) que vai receber dinheiro: quanto falta nela e quanto disso são juros. */
data class CompraAPagar(val obrigacao: Obrigacao, val restante: Long, val jurosPendentes: Long)

/** O que o pagamento faz numa compra. */
data class ParteDasCompras(val compra: CompraAPagar, val plano: PlanoDePagamento) {
    /** Juros do parcelamento que viram despesa neste pagamento (o desconto consome primeiro os juros). */
    val juros: Long get() = VisaoCredito.jurosDoPagamento(plano.totalPago - plano.encargo, compra.restante, compra.jurosPendentes, plano.abatimento)
    /** Quanto o restante da compra diminui (o encargo não conta: ele entra e sai junto). */
    val quitado: Long get() = plano.totalPago - plano.encargo + plano.abatimento
}

data class PlanoDasCompras(val partes: List<ParteDasCompras>, val classificacao: ClassificacaoDiferenca?) {
    val totalPago: Long get() = partes.sumOf { it.plano.totalPago }
    val juros: Long get() = partes.sumOf { it.juros }
    val encargo: Long get() = partes.sumOf { it.plano.encargo }
    val abatimento: Long get() = partes.sumOf { it.plano.abatimento }
    val restanteDepois: Long get() = partes.sumOf { it.plano.restanteDepois }
}

sealed interface ResultadoDasCompras {
    data class Pronto(val plano: PlanoDasCompras) : ResultadoDasCompras
    data class PrecisaClassificar(val opcoes: List<ClassificacaoDiferenca>, val diferenca: Long) : ResultadoDasCompras
    data class Invalido(val mensagem: String) : ResultadoDasCompras
}

object PagamentoDeCompras {

    /**
     * Divide [diferenca] na proporção de cada restante; a última fecha os centavos. Com [aMenos],
     * cada compra ainda recebe pelo menos R$ 0,01: o que não couber na última passa para as outras.
     */
    fun dividir(restantes: List<Long>, diferenca: Long, aMenos: Boolean): List<Long> {
        val total = restantes.sum()
        val partes = LongArray(restantes.size) { i ->
            // BigInteger: centavos × centavos não cabem num Long nos valores mais altos.
            BigInteger.valueOf(diferenca).multiply(BigInteger.valueOf(restantes[i])).divide(BigInteger.valueOf(total)).toLong()
        }
        partes[partes.lastIndex] += diferenca - partes.sum()
        if (aMenos) {
            var sobra = 0L
            for (i in partes.indices) { val teto = restantes[i] - 1; if (partes[i] > teto) { sobra += partes[i] - teto; partes[i] = teto } }
            for (i in partes.indices.reversed()) { val cabe = minOf(sobra, restantes[i] - 1 - partes[i]); partes[i] += cabe; sobra -= cabe }
            require(sobra == 0L) { "diferença maior que o que dá para dividir" }
        }
        return partes.toList()
    }

    /** O valor pago de cada compra quando se paga [valorPago] no total (antes de o dono corrigir). */
    fun sugerir(compras: List<CompraAPagar>, valorPago: Long): List<Long> {
        val restantes = compras.map { it.restante }
        val total = restantes.sum()
        return when {
            compras.isEmpty() || valorPago == total -> restantes
            valorPago < compras.size -> restantes.map { 0L }
            valorPago < total -> dividir(restantes, total - valorPago, aMenos = true).mapIndexed { i, d -> restantes[i] - d }
            else -> dividir(restantes, valorPago - total, aMenos = false).mapIndexed { i, d -> restantes[i] + d }
        }
    }

    /**
     * O plano de pagar [valorPago] por [compras]. Valor diferente do total exige [classificacao]
     * (as mesmas opções de [Pagamentos.planejar]). [porCompra] = os valores corrigidos pelo dono
     * (compra → valor pago); as outras ficam com a divisão sugerida, e a soma tem de bater.
     */
    fun planejar(
        compras: List<CompraAPagar>, valorPago: Long, classificacao: ClassificacaoDiferenca?, porCompra: Map<String, Long> = emptyMap(),
    ): ResultadoDasCompras {
        if (compras.isEmpty()) return ResultadoDasCompras.Invalido("Escolha pelo menos uma compra.")
        if (valorPago <= 0) return ResultadoDasCompras.Invalido("O valor pago precisa ser maior que zero.")
        val total = compras.sumOf { it.restante }
        val opcoes = if (valorPago < total) ClassificacaoDiferenca.quandoPagaMenos else ClassificacaoDiferenca.quandoPagaMais
        if (valorPago != total && classificacao !in opcoes) return ResultadoDasCompras.PrecisaClassificar(opcoes, kotlin.math.abs(total - valorPago))
        if (porCompra.isEmpty() && valorPago < compras.size) return ResultadoDasCompras.Invalido("O valor pago é pequeno demais para dividir entre ${compras.size} compras.")
        val valores = sugerir(compras, valorPago).mapIndexed { i, v -> porCompra[compras[i].obrigacao.id] ?: v }
        if (valores.sum() != valorPago) return ResultadoDasCompras.Invalido(
            "A soma das compras (${Dinheiro.formatar(valores.sum())}) não bate com o valor pago (${Dinheiro.formatar(valorPago)}).")
        val partes = compras.mapIndexed { i, c ->
            val nome = c.obrigacao.descricao
            if (valores[i] <= 0) return ResultadoDasCompras.Invalido("Diga quanto você pagou de “$nome” ou desmarque a compra.")
            if (valorPago <= total && valores[i] > c.restante) return ResultadoDasCompras.Invalido("O valor de “$nome” passa do que falta nela (${Dinheiro.formatar(c.restante)}).")
            if (valorPago >= total && valores[i] < c.restante) return ResultadoDasCompras.Invalido("O valor de “$nome” é menor do que falta nela (${Dinheiro.formatar(c.restante)}).")
            when (val r = Pagamentos.planejar(c.restante, valores[i], classificacao)) {
                is ResultadoPlano.Pronto -> ParteDasCompras(c, r.plano)
                is ResultadoPlano.PrecisaClassificar -> return ResultadoDasCompras.PrecisaClassificar(r.opcoes, r.diferenca)
                is ResultadoPlano.Invalido -> return ResultadoDasCompras.Invalido(r.mensagem)
            }
        }
        return ResultadoDasCompras.Pronto(PlanoDasCompras(partes, classificacao.takeIf { valorPago != total }))
    }

    /** As compras em aberto do cartão, de todas as faturas, da mais antiga para a mais nova. */
    fun emAberto(v: VisaoCredito, contaId: String, hoje: LocalDate): List<CompraAPagar> =
        v.faturas(contaId, hoje).flatMap { it.parcelas }.filter { it.restante > 0 }.map { CompraAPagar(it.obrigacao, it.restante, it.jurosPendentes) }

    /** Quanto falta nas faturas que "Um valor" cobre: a de [ateMes] e as anteriores em aberto. */
    fun totalAte(v: VisaoCredito, contaId: String, ateMes: YearMonth, hoje: LocalDate): Long =
        v.faturas(contaId, hoje).filter { it.mes <= ateMes }.sumOf { it.restante }

    /**
     * "Um valor" com desconto ou outro abatimento: as compras de todas as faturas até [ateMes], cada
     * uma com a parte que ainda falta (o que os abatimentos gerais já cobriram fica de fora).
     */
    fun dasFaturasAte(v: VisaoCredito, contaId: String, ateMes: YearMonth, hoje: LocalDate): List<CompraAPagar> {
        val porId = v.faturas(contaId, hoje).flatMap { it.parcelas }.associateBy { it.obrigacao.id }
        return v.distribuir(contaId, totalAte(v, contaId, ateMes, hoje), ateMes, hoje).partes
            .filterIsInstance<ParteDoPagamento.FaturaInteira>().flatMap { it.aplicacoes }
            .map { (id, falta) -> porId.getValue(id).let { CompraAPagar(it.obrigacao, falta, it.jurosPendentes) } }
    }

    /**
     * Os juros que precisam sair junto porque a fatura ficou menor que eles. Só acontece numa fatura
     * com abatimentos gerais: o que falta nela nunca pode ser menor que os juros a pagar, senão o
     * devido (que não tem juros) ficaria negativo. Devolve parcela → juros.
     */
    fun jurosQueNaoCabem(faturas: List<Fatura>, plano: PlanoDasCompras): Map<String, Long> {
        val partes = plano.partes.associateBy { it.compra.obrigacao.id }
        val resultado = linkedMapOf<String, Long>()
        for (f in faturas.filter { f -> f.parcelas.any { it.obrigacao.id in partes } }) {
            val pendentes = f.parcelas.map { p ->
                val parte = partes[p.obrigacao.id]
                p.obrigacao.id to when {
                    parte == null -> p.jurosPendentes
                    parte.plano.restanteDepois == 0L -> 0L
                    else -> p.jurosPendentes - parte.juros
                }
            }
            val restante = f.restante - f.parcelas.sumOf { partes[it.obrigacao.id]?.quitado ?: 0 }
            var sobra = pendentes.sumOf { it.second } - restante
            for ((id, j) in pendentes) {
                if (sobra <= 0) break
                val tirar = minOf(sobra, j)
                if (tirar > 0) { resultado[id] = tirar; sobra -= tirar }
            }
        }
        return resultado
    }
}
