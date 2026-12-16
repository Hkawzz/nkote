package com.hkawzz.nkote.ui

import com.hkawzz.nkote.dominio.Dinheiro
import com.hkawzz.nkote.dominio.Fatura
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.ui.componentes.textoDaCompraEJuros
import com.hkawzz.nkote.ui.credito.ordemDasFaturas
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

/** v0.12 (item 1): "Falta pagar" e a ordem das faturas. Só texto e ordem: nenhum cálculo muda. Dados fictícios. */
class FaltaPagarTest {
    /** O caso que confundia: devido R$ 68,25 + juros R$ 62,49 = 3 parcelas de R$ 43,58. */
    @Test
    fun `falta pagar soma o devido e os juros e a linha separa os dois`() {
        val devido = 6_825L
        val juros = 6_249L
        assertEquals(3 * 4_358L, devido + juros)
        assertEquals("${Dinheiro.formatar(6_825)} da compra + ${Dinheiro.formatar(6_249)} de juros", textoDaCompraEJuros(devido, juros))
    }

    private fun fatura(mes: YearMonth, restante: Long) = Fatura(
        "c", mes, mes.atDay(10), emptyList(), 0, restante,
        if (restante > 0) StatusObrigacao.PENDENTE else StatusObrigacao.QUITADA,
    )

    @Test
    fun `abertas por vencimento e pagas da mais recente para a mais antiga`() {
        val m = { mes: Int, ano: Int -> YearMonth.of(ano, mes) }
        // Como o dono viu: janeiro, fevereiro, março em aberto; junho, julho e agosto pagas.
        val faturas = listOf(
            fatura(m(6, 2026), 0), fatura(m(7, 2026), 0), fatura(m(8, 2026), 0),
            fatura(m(1, 2027), 5_000), fatura(m(2, 2027), 5_000), fatura(m(3, 2027), 5_000),
        )
        val (abertas, pagas) = ordemDasFaturas(faturas.shuffled(java.util.Random(7)))
        assertEquals(listOf(m(1, 2027), m(2, 2027), m(3, 2027)), abertas.map { it.mes })
        assertEquals(listOf(m(8, 2026), m(7, 2026), m(6, 2026)), pagas.map { it.mes })
    }
}
