package com.hkawzz.nkote.dominio

import com.hkawzz.nkote.rascunhos.AreaDaFolha
import com.hkawzz.nkote.rascunhos.lugarParaInserir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.0 (item 6, ADR 0060): o item novo entra sempre dentro do que está à vista. */
class LugarParaInserirTest {
    private val vista = AreaDaFolha(1_000f, 2_000f, 800f, 600f)
    private fun lugar(ocupados: List<AreaDaFolha> = emptyList(), sel: AreaDaFolha? = null, v: AreaDaFolha = vista, n: Int = 0) =
        lugarParaInserir(v, 220f, 72f, ocupados, sel, n).let { (x, y) -> AreaDaFolha(x, y, 220f, 72f) }

    @Test fun `sem nada na folha entra no meio da vista`() = assertEquals(AreaDaFolha(1_290f, 2_264f, 220f, 72f), lugar())

    @Test fun `abaixo do selecionado, e ao lado quando embaixo nao cabe`() {
        val s = AreaDaFolha(1_100f, 2_100f, 220f, 72f)
        assertEquals(AreaDaFolha(1_100f, 2_184f, 220f, 72f), lugar(listOf(s), s))
        val noFim = AreaDaFolha(1_100f, 2_520f, 220f, 72f)
        assertEquals(AreaDaFolha(1_332f, 2_520f, 220f, 72f), lugar(listOf(noFim), noFim))
    }

    @Test fun `selecionado fora da vista nao conta`() {
        val longe = AreaDaFolha(0f, 0f, 220f, 72f)
        assertEquals(lugar(), lugar(listOf(longe), longe))
    }

    @Test fun `trinta insercoes seguidas ficam todas a vista, sem cobrir enquanto ha lugar`() {
        val postos = mutableListOf<AreaDaFolha>()
        repeat(30) { n ->
            val a = lugar(postos, postos.lastOrNull(), n = n)
            assertTrue("inserção $n fora da vista: $a", vista.contem(a))
            if (n < 8) assertTrue("inserção $n cobriu outra: $a", postos.none { it.cruza(a) })
            postos += a
        }
    }

    @Test fun `item maior que a vista entra com o comeco a vista`() {
        val zoomAlto = AreaDaFolha(50f, 60f, 100f, 150f)
        assertEquals(50f, lugar(v = zoomAlto).x)
    }
}
