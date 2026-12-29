package com.hkawzz.nkote.apagar

import com.hkawzz.nkote.dados.Visoes
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.OrigemObrigacao
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.dominio.TipoEmprestimo
import java.time.LocalDate
import java.time.YearMonth

// A pagar do mês (PC 0.1.2; no :nucleo desde a v0.13, para os Rascunhos do celular). Todos os números vêm do :nucleo (VisaoAPagar, VisaoCredito e
// VisaoEmprestimos), com os MESMOS filtros de mês que a tela A pagar do celular usa
// (APagarTela.kt). Aqui só se junta tudo numa lista única. Nada é gravado.

enum class TipoDeItem(val rotulo: String) {
    CONTA_FIXA("Conta fixa"),
    CONTA_AVULSA("Conta avulsa"),
    FATURA("Fatura"),
    CREDIARIO("Crediário"),
    EMPRESTIMO("Empréstimo"),
}

/** Uma linha da lista de A pagar: conta, fatura, mês de crediário ou parcela de empréstimo. */
data class ItemAPagar(
    val id: String,
    val tipo: TipoDeItem,
    val nome: String,
    val vencimento: LocalDate?,
    /** Quanto falta pagar (zero se paga). */
    val restante: Long,
    /** Valor para mostrar: o que falta; se já está paga, o que foi pago. */
    val valor: Long,
    val pago: Long,
    val status: StatusObrigacao,
    /** Mês de referência, quando difere do mês visto (pendência antiga). */
    val referencia: YearMonth?,
    /** Categoria (contas), conta de crédito (faturas) ou empréstimo (parcelas) para o ícone. */
    val categoriaId: String? = null,
    val contaId: String? = null,
    val emprestimoId: String? = null,
)

data class ListaAPagar(
    val atrasadas: List<ItemAPagar>,
    val aVencer: List<ItemAPagar>,
    val pagas: List<ItemAPagar>,
) {
    // v1.0.0 (regra 7.6): as seções da tela, iguais no celular e no PC. O que já venceu fica em
    // [atrasadas]; o resto em aberto se divide pelo mês da própria conta, sem repetir nada.

    /** Contas do próprio mês que ainda não venceram (ou não têm vencimento). */
    val doMes: List<ItemAPagar> get() = aVencer.filter { it.referencia == null }
    /** "De meses anteriores, a vencer": de meses anteriores ao visto, com vencimento que ainda não chegou. */
    val deAntesAVencer: List<ItemAPagar> get() = aVencer.filter { it.referencia != null && it.vencimento != null }
    /** "Sem vencimento, de meses anteriores". */
    val deAntesSemVencimento: List<ItemAPagar> get() = aVencer.filter { it.referencia != null && it.vencimento == null }

    /** Falta pagar = tudo o que não está pago (igual ao "Falta pagar" do celular). */
    val falta: Long get() = (atrasadas + aVencer).sumOf { it.restante }
    val jaPago: Long get() = pagas.sumOf { it.valor } + (atrasadas + aVencer).sumOf { it.pago }
    val totalAtrasadas: Long get() = atrasadas.sumOf { it.restante }
    val emAberto: Int get() = atrasadas.size + aVencer.size
    fun porTipo(): Map<TipoDeItem, Long> =
        (atrasadas + aVencer).groupBy { it.tipo }.mapValues { (_, l) -> l.sumOf { it.restante } }
}

fun montarAPagar(v: Visoes, mes: YearMonth, hoje: LocalDate): ListaAPagar {
    val va = v.aPagar
    val vc = v.credito
    val ve = v.emprestimos
    val itens = mutableListOf<ItemAPagar>()

    // Contas (fixas e avulsas): as do mês e as pendentes de meses anteriores. As parcelas de
    // cartão/crediário aparecem por fatura e as de empréstimo pelo empréstimo (abaixo).
    // v1.0.0: uma conta "levada" (v0.6) vale pela situação real dela: enquanto falta pagar, entra
    // como conta do mês dela; paga, fica só no mês dela. A marcação continua guardada no banco.
    val contas = (va.doMes(mes, hoje) + va.pendentesAnteriores(mes, hoje))
        .distinctBy { it.obrigacao.id }
        .filter { s -> val m = s.obrigacao.mesReferencia; m == mes || (m != null && m < mes && s.status != StatusObrigacao.QUITADA) }
        .filter { it.obrigacao.emprestimoId == null && it.obrigacao.origem != OrigemObrigacao.EMPRESTIMO }
    for (s in contas) {
        val o = s.obrigacao
        itens += ItemAPagar(
            o.id, if (o.origem == OrigemObrigacao.FIXA) TipoDeItem.CONTA_FIXA else TipoDeItem.CONTA_AVULSA, o.descricao, o.vencimento,
            restante = if (s.status == StatusObrigacao.QUITADA) 0 else maxOf(0, s.restante),
            valor = if (s.status == StatusObrigacao.QUITADA) o.valorPrevisto + s.acrescimos - s.abatimentos else s.restante,
            pago = s.pago, status = s.status, referencia = o.mesReferencia.takeIf { it != mes }, categoriaId = o.categoriaId,
        )
    }

    // Faturas de cartão e meses de crediário: as deste mês e as de meses anteriores em aberto.
    for (c in vc.contasDeCredito) for (f in vc.faturas(c.id, hoje)) {
        if (!(f.mes == mes || (f.mes < mes && f.emAberto))) continue
        itens += ItemAPagar(
            "fatura-${c.id}-${f.mes}", if (c.natureza == Natureza.CARTAO) TipoDeItem.FATURA else TipoDeItem.CREDIARIO,
            (if (c.natureza == Natureza.CARTAO) "Fatura " else "Parcelas ") + c.nome, f.vencimento,
            restante = f.restante, valor = if (f.restante > 0) f.restante else f.total, pago = f.pago, status = f.status,
            referencia = f.mes.takeIf { it != mes }, contaId = c.id,
        )
    }

    // Empréstimos que EU devo: parcelas do mês e as atrasadas ou em aberto de meses anteriores.
    for (s in ve.situacoes(TipoEmprestimo.RECEBIDO, hoje)) for (p in s.parcelas) {
        val m = p.obrigacao.mesReferencia
        if (!(m == mes || (m != null && m < mes && p.restante > 0))) continue
        val status = if (p.atrasada) StatusObrigacao.ATRASADA else p.situacao.status
        itens += ItemAPagar(
            p.obrigacao.id, TipoDeItem.EMPRESTIMO, p.obrigacao.descricao, p.obrigacao.vencimento,
            restante = p.restante, valor = if (p.restante > 0) p.restante else p.obrigacao.valorPrevisto, pago = p.situacao.pago,
            status = status, referencia = m?.takeIf { it != mes }, contaId = s.emprestimo.contaId, emprestimoId = s.emprestimo.id,
        )
    }

    val (pagas, abertas) = itens.partition { it.restante <= 0 }
    val (atrasadas, aVencer) = abertas.partition { it.status == StatusObrigacao.ATRASADA }
    val data = compareBy<ItemAPagar> { it.vencimento == null }.thenBy { it.vencimento }
    return ListaAPagar(atrasadas.sortedWith(data), aVencer.sortedWith(data), pagas.sortedWith(data))
}
