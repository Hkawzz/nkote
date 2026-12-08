package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Analises
import com.hkawzz.nkote.dominio.Periodo
import com.hkawzz.nkote.dominio.TipoEmprestimo
import java.time.LocalDate
import java.time.YearMonth

/**
 * v0.10 (ADR 0039): os números principais das visões, como texto, para comparar o mesmo banco
 * aberto no Android e na JVM (portão da etapa A): saldos, resumo, faturas, A pagar,
 * empréstimos, caixinhas com as partes e Análises dos últimos 12 meses.
 */
object Paridade {
    fun numeros(v: Visoes, hoje: LocalDate): Map<String, String> {
        val n = linkedMapOf<String, String>()
        val f = v.financeira
        n["resumo"] = f.resumo.toString()
        for (c in f.contas) n["saldo:${c.nome}"] = f.saldo(c.id).toString()
        for (c in v.credito.contasDeCredito) {
            n["devido:${c.nome}"] = v.credito.devido(c.id).toString()
            for (fat in v.credito.faturas(c.id, hoje)) n["fatura:${c.nome}:${fat.mes}"] = "${fat.total}|${fat.restante}|${fat.status}|${fat.vencimento}"
        }
        val mes = YearMonth.from(hoje)
        for (s in v.aPagar.doMes(mes, hoje)) n["apagar:${s.obrigacao.descricao}"] = "${s.restante}|${s.status}"
        n["apagar:anteriores"] = v.aPagar.pendentesAnteriores(mes, hoje).sumOf { it.restante }.toString()
        for (t in TipoEmprestimo.entries) for (s in v.emprestimos.situacoes(t, hoje)) n["emprestimo:${s.emprestimo.descricao}"] = s.parcelas.joinToString { "${it.restante}/${it.diasDeAtraso}" }
        for (o in f.objetivos.objetivos) {
            n["caixinha:${o.nome}"] = f.objetivos.guardado(o.id).toString()
            n["partes:${o.nome}"] = f.objetivos.partesDe(o.id).toString()
        }
        val periodo = Periodo(mes.minusMonths(11), mes)
        n["analises:totais"] = Analises.totais(f.movimentacoes, periodo).toString()
        n["analises:fluxo"] = Analises.fluxo(f.contas, f.movimentacoes, periodo).toString()
        n["analises:categorias"] = Analises.despesasPorCategoria(f.movimentacoes, f.categorias, periodo).joinToString { "${it.categoria?.nome}=${it.total}" }
        n["analises:emprestimos"] = Analises.emprestimos(v.emprestimos, periodo, hoje).toString()
        return n
    }
}
