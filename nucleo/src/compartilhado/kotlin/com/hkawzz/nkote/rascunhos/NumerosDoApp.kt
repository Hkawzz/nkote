package com.hkawzz.nkote.rascunhos

import com.hkawzz.nkote.apagar.montarAPagar
import com.hkawzz.nkote.dados.Visoes
import com.hkawzz.nkote.dominio.Analises
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.Objetivo
import com.hkawzz.nkote.dominio.Periodo
import com.hkawzz.nkote.dominio.TipoEmprestimo
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** O desenho do ícone de um número (cada app escolhe o ícone dele). */
enum class SimboloDoNumero { CARTEIRA, POUPANCA, PRESENTE, CONTA, CALENDARIO, PAGO, ALERTA, DEVO, ME_DEVEM, CARTAO, ENTRADAS, SAIDAS, RESULTADO, CAIXINHA }

/** A cor do número: o lilás do app, verde de entrada, rosa de despesa, ou a da [NumeroDoApp.conta] / [NumeroDoApp.objetivo]. */
enum class TomDoNumero { LILAS, VERDE, ROSA, PROPRIO }

/**
 * Um número do app que pode ir para um rascunho. [chave] acha o mesmo número de novo depois (as chaves
 * são as mesmas do PC 0.3/0.4: os rascunhos já salvos continuam achando os seus números).
 */
data class NumeroDoApp(
    val chave: String,
    val grupo: String,
    val rotulo: String,
    val valor: Long,
    val simbolo: SimboloDoNumero,
    val tom: TomDoNumero,
    /** A conta (contas e cartões), para o ícone e a cor dela. */
    val conta: Conta? = null,
    /** A caixinha, para o ícone e a cor dela. */
    val objetivo: Objetivo? = null,
)

/**
 * PC 0.3.0; no :nucleo desde a v0.13 (ADR 0053): os números que o "Inserir número" oferece. Saem das
 * MESMAS visões e das MESMAS contas que as telas mostram (Início, Contas, Cartões, A pagar, Empréstimos,
 * Caixinhas): nada é recalculado de outro jeito e nada é gravado.
 */
object NumerosDoApp {
    const val RESUMO = "Resumo"
    const val CONTAS = "Contas"
    const val CARTOES = "Cartões e crediários"
    const val A_PAGAR = "A pagar do mês"
    const val EMPRESTIMOS = "Empréstimos"
    const val CAIXINHAS = "Caixinhas"
    const val MES = "Mês atual"
    val grupos = listOf(RESUMO, CONTAS, CARTOES, A_PAGAR, EMPRESTIMOS, CAIXINHAS, MES)

    fun lista(visoes: Visoes, hoje: LocalDate): List<NumeroDoApp> = buildList {
        val v = visoes.financeira
        val res = v.resumo
        // Resumo: o destaque da Início.
        add(NumeroDoApp("resumo.disponivel", RESUMO, "Saldo disponível", res.disponivel, SimboloDoNumero.CARTEIRA, TomDoNumero.LILAS))
        add(NumeroDoApp("resumo.total", RESUMO, "Saldo total", res.dinheiroProprio, SimboloDoNumero.CARTEIRA, TomDoNumero.LILAS))
        add(NumeroDoApp("resumo.guardado", RESUMO, "Guardado", res.reservado, SimboloDoNumero.POUPANCA, TomDoNumero.LILAS))
        add(NumeroDoApp("resumo.beneficios", RESUMO, "Benefícios", res.totalBeneficios, SimboloDoNumero.PRESENTE, TomDoNumero.LILAS))

        // Contas: as próprias e os benefícios (não arquivados), como na Início.
        for (c in v.contas.filter { it.natureza == Natureza.PROPRIO && !it.arquivada }) {
            add(NumeroDoApp("conta.${c.id}", CONTAS, c.nome, v.saldo(c.id), SimboloDoNumero.CONTA, TomDoNumero.PROPRIO, conta = c))
        }
        for (b in res.beneficios.filter { !it.conta.arquivada }) {
            add(NumeroDoApp("conta.${b.conta.id}", CONTAS, b.conta.nome, b.saldo, SimboloDoNumero.CONTA, TomDoNumero.PROPRIO, conta = b.conta))
        }

        // Cartões e crediários: a "fatura atual" com a mesma regra da tela Cartões.
        val vc = visoes.credito
        val mesAtual = YearMonth.from(hoje)
        val credito = vc.contasDeCredito.filter { !it.arquivada }
        for (c in credito) {
            val faturas = vc.faturas(c.id, hoje)
            val atual = faturas.firstOrNull { it.emAberto } ?: faturas.lastOrNull { it.mes <= mesAtual } ?: faturas.lastOrNull()
            if (atual != null) add(NumeroDoApp("cartao.${c.id}.atual", CARTOES, "${c.nome} · fatura atual", if (atual.emAberto) atual.restante else atual.total, SimboloDoNumero.CONTA, TomDoNumero.PROPRIO, conta = c))
            faturas.firstOrNull { atual != null && it.mes > atual.mes }?.let { p ->
                add(NumeroDoApp("cartao.${c.id}.proxima", CARTOES, "${c.nome} · próxima fatura", if (p.emAberto) p.restante else p.total, SimboloDoNumero.CONTA, TomDoNumero.PROPRIO, conta = c))
            }
            // PC 0.4.0 (item 1): "falta pagar" (devido + juros) é o número das telas; o "devido" (só a
            // compra) continua com a mesma chave, para os rascunhos que já o usam.
            add(NumeroDoApp("cartao.${c.id}.faltaPagar", CARTOES, "${c.nome} · falta pagar", vc.devido(c.id) + vc.jurosAPagar(c.id, hoje), SimboloDoNumero.CONTA, TomDoNumero.PROPRIO, conta = c))
            add(NumeroDoApp("cartao.${c.id}.devido", CARTOES, "${c.nome} · devido (só a compra)", vc.devido(c.id), SimboloDoNumero.CONTA, TomDoNumero.PROPRIO, conta = c))
        }
        if (credito.isNotEmpty()) {
            add(NumeroDoApp("cartoes.faltaPagar", CARTOES, "Total a pagar em cartões e crediários", credito.sumOf { vc.devido(it.id) + vc.jurosAPagar(it.id, hoje) }, SimboloDoNumero.CARTAO, TomDoNumero.LILAS))
            add(NumeroDoApp("cartoes.devido", CARTOES, "Total devido em cartões e crediários (só as compras)", credito.sumOf { vc.devido(it.id) }, SimboloDoNumero.CARTAO, TomDoNumero.LILAS))
        }

        // A pagar do mês: os três quadros da tela A pagar.
        val ap = montarAPagar(visoes, mesAtual, hoje)
        add(NumeroDoApp("apagar.falta", A_PAGAR, "Falta pagar", ap.falta, SimboloDoNumero.CALENDARIO, TomDoNumero.LILAS))
        add(NumeroDoApp("apagar.pago", A_PAGAR, "Já pago", ap.jaPago, SimboloDoNumero.PAGO, TomDoNumero.VERDE))
        add(NumeroDoApp("apagar.atrasadas", A_PAGAR, "Atrasadas", ap.totalAtrasadas, SimboloDoNumero.ALERTA, TomDoNumero.ROSA))

        // Empréstimos: os quadros da tela Empréstimos.
        val ve = visoes.emprestimos
        add(NumeroDoApp("emprestimos.devo", EMPRESTIMOS, "Eu devo", ve.situacoes(TipoEmprestimo.RECEBIDO, hoje).sumOf { it.restante }, SimboloDoNumero.DEVO, TomDoNumero.ROSA))
        add(NumeroDoApp("emprestimos.medevem", EMPRESTIMOS, "Me devem", ve.situacoes(TipoEmprestimo.CONCEDIDO, hoje).sumOf { it.restante }, SimboloDoNumero.ME_DEVEM, TomDoNumero.VERDE))

        // Caixinhas ativas, como na tela Caixinhas.
        for (s in v.objetivos.ativos.sortedByDescending { it.guardado }) {
            add(NumeroDoApp("caixinha.${s.objetivo.id}", CAIXINHAS, s.objetivo.nome, s.guardado, SimboloDoNumero.CAIXINHA, TomDoNumero.PROPRIO, objetivo = s.objetivo))
        }

        // Mês atual: o "Resumo do mês" da Início.
        val fluxo = Analises.fluxo(v.contas, v.movimentacoes, Periodo(mesAtual, mesAtual))
        add(NumeroDoApp("mes.entradas", MES, "Entradas do mês", fluxo.entrou, SimboloDoNumero.ENTRADAS, TomDoNumero.VERDE))
        add(NumeroDoApp("mes.saidas", MES, "Saídas do mês", fluxo.saiu, SimboloDoNumero.SAIDAS, TomDoNumero.ROSA))
        add(NumeroDoApp("mes.resultado", MES, "Resultado do mês", fluxo.saldo, SimboloDoNumero.RESULTADO, if (fluxo.saldo >= 0) TomDoNumero.VERDE else TomDoNumero.ROSA))
    }

    /** O número de agora para uma [chave] (null se ele não existe mais, ex.: conta arquivada). */
    fun valorDe(chave: String, lista: List<NumeroDoApp>): NumeroDoApp? = lista.firstOrNull { it.chave == chave }

    /** Busca sem acento e sem diferença de maiúsculas, no nome e no grupo. */
    fun buscar(lista: List<NumeroDoApp>, termo: String): List<NumeroDoApp> {
        val t = sem(termo.trim())
        if (t.isEmpty()) return lista
        return lista.filter { t in sem(it.rotulo) || t in sem(it.grupo) }
    }

    private val ptBR: Locale = Locale.forLanguageTag("pt-BR")
    private fun sem(s: String) = Normalizer.normalize(s.lowercase(ptBR), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}
