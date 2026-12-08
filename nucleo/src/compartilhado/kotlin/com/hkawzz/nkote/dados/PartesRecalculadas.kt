package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.PartesCaixinha
import com.hkawzz.nkote.dominio.TipoMovimentacao
import java.time.LocalDate

// v0.9 (item 7, ADR 0036): as partes das caixinhas recalculadas pelo histórico. A regra fica
// em PartesCaixinha.recalcular (Kotlin puro); aqui só a leitura e a gravação, nos dois
// caminhos que precisam dela: a migração 8 → 9 e a restauração de backups de antes da v0.9.

fun ParteCaixinhaEntidade.paraDominio() = com.hkawzz.nkote.dominio.LinhaParte(
    id, caixinhaId, parteContaId, valorCentavos, movimentacaoId, grupoId, LocalDate.parse(data),
)

private fun MovimentacaoEntidade.paraRecalculo() = PartesCaixinha.Mov(
    id, TipoMovimentacao.valueOf(tipo), LocalDate.parse(data), valorCentavos, contaId, contaDestinoId, criadoEm,
)

private fun idDaLinha(m: PartesCaixinha.Mov, i: Int) = "parte-${m.id}-$i"

/** Linhas recalculadas a partir das contas e movimentações (as excluídas não contam). */
fun partesRecalculadas(contas: List<ContaEntidade>, movimentacoes: List<MovimentacaoEntidade>): List<ParteCaixinhaEntidade> {
    val caixinhas = contas.filter { it.natureza == Natureza.CAIXINHA.name }.map { it.id }.toSet()
    if (caixinhas.isEmpty()) return emptyList()
    val movs = movimentacoes.filter { it.excluidoEm == null && (it.contaId in caixinhas || it.contaDestinoId in caixinhas) }
    val criado = movs.associate { it.id to it.criadoEm }
    return PartesCaixinha.recalcular(caixinhas, movs.map { it.paraRecalculo() }, ::idDaLinha).map { l ->
        val quando = criado[l.movimentacaoId] ?: 0
        ParteCaixinhaEntidade(l.id, l.caixinhaId, l.parteContaId, l.valor, l.movimentacaoId, l.grupoId, l.data.toString(), quando, quando, null)
    }
}
