package com.hkawzz.nkote.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.0 (item 12, ADR 0058): a divisão da diferença entre as compras escolhidas. */
class PagamentoDeComprasTest {
    private fun compra(id: String, restante: Long, juros: Long = 0) = CompraAPagar(Obrigacao(id, OrigemObrigacao.PARCELA, id, restante), restante, juros)

    @Test fun `divide na proporcao e a ultima fecha os centavos`() {
        assertEquals(listOf(33L, 33L, 34L), PagamentoDeCompras.dividir(listOf(3_333, 3_333, 3_334), 100, aMenos = true))
        assertEquals(listOf(250L, 750L), PagamentoDeCompras.dividir(listOf(10_000, 30_000), 1_000, aMenos = true))
        assertEquals(listOf(600L), PagamentoDeCompras.dividir(listOf(10_000), 600, aMenos = false))
    }

    @Test fun `nenhuma compra perde mais do que tem, nem fica com pagamento zero`() {
        // Só com a sobra na última, a de R$ 0,01 ficaria negativa.
        assertEquals(listOf(99L, 99L, 0L), PagamentoDeCompras.dividir(listOf(100, 100, 1), 198, aMenos = true))
        for (dif in 0L..198L) {
            val d = PagamentoDeCompras.dividir(listOf(100, 1, 100), dif, aMenos = true)
            assertEquals(dif, d.sum()); assertTrue(d[0] in 0..99 && d[1] == 0L && d[2] in 0..99)
        }
    }

    @Test fun `valores grandes nao estouram`() {
        val m = Dinheiro.LIMITE_CENTAVOS
        assertEquals(m / 2 * 2, PagamentoDeCompras.dividir(listOf(m, m), m / 2 * 2, aMenos = true).sum())
        assertEquals(listOf(m / 2, m / 2), PagamentoDeCompras.dividir(listOf(m, m), m / 2 * 2, aMenos = true))
    }

    @Test fun `sem diferenca nao pergunta e com diferenca pergunta sem nada marcado`() {
        val l = listOf(compra("a", 10_000), compra("b", 5_000))
        assertTrue(PagamentoDeCompras.planejar(l, 15_000, null) is ResultadoDasCompras.Pronto)
        assertEquals(ClassificacaoDiferenca.quandoPagaMenos, (PagamentoDeCompras.planejar(l, 14_000, null) as ResultadoDasCompras.PrecisaClassificar).opcoes)
        val mais = PagamentoDeCompras.planejar(l, 16_000, ClassificacaoDiferenca.DESCONTO) as ResultadoDasCompras.PrecisaClassificar
        assertEquals(ClassificacaoDiferenca.quandoPagaMais, mais.opcoes); assertEquals(1_000L, mais.diferenca)
    }

    @Test fun `o plano diz os juros, o desconto e o que falta`() {
        val l = listOf(compra("a", 10_000, juros = 1_000))
        val p = (PagamentoDeCompras.planejar(l, 9_400, ClassificacaoDiferenca.DESCONTO) as ResultadoDasCompras.Pronto).plano
        assertEquals(400L, p.juros); assertEquals(600L, p.abatimento); assertEquals(0L, p.restanteDepois); assertEquals(9_400L, p.totalPago)
        val parcial = (PagamentoDeCompras.planejar(l, 5_000, ClassificacaoDiferenca.PARCIAL) as ResultadoDasCompras.Pronto).plano
        assertEquals(500L, parcial.juros); assertEquals(5_000L, parcial.restanteDepois)
    }
}
