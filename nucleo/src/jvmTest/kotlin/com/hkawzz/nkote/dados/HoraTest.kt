package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Horas
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** v0.12 (ADR 0045): a hora da movimentação. Valores fictícios. */
class HoraTest {
    @Test
    fun `ler e formatar a hora`() {
        assertEquals(LocalTime.of(14, 32), Horas.ler("14:32"))
        assertEquals(LocalTime.of(14, 32), Horas.ler("1432"))
        assertEquals(LocalTime.of(9, 5), Horas.ler(" 9:05 "))
        assertEquals(LocalTime.of(9, 0), Horas.ler("9"))
        assertNull(Horas.ler(""))
        assertEquals(Horas.INVALIDA, Horas.ler("25:00"))
        assertEquals(Horas.INVALIDA, Horas.ler("12:60"))
        assertEquals(Horas.INVALIDA, Horas.ler("meio-dia"))
        assertEquals("07:05", Horas.formatar(LocalTime.of(7, 5)))
        assertEquals(14 * 60 + 32, Horas.paraMinutos(LocalTime.of(14, 32)))
        assertEquals(LocalTime.of(14, 32), Horas.deMinutos(14 * 60 + 32))
        assertNull(Horas.deMinutos(null))
        assertNull(Horas.deMinutos(1440))
    }

    @Test
    fun `no mesmo dia a mais recente primeiro e as sem hora no fim`() = runBlocking {
        val banco = AberturaDeBackup.bancoEmMemoria()
        try {
            val s = ServicosDoNucleo(banco, RelogioDeTeste())
            CenarioFicticio.montar(s)
            val pix = banco.sincronizacaoDao().contas().first { it.nome == "Pix Banco" }.id
            val dia = LocalDate.of(2026, 11, 28)
            fun nova(desc: String, hora: LocalTime?) = Movimentacao("", TipoMovimentacao.DESPESA, dia, 100, pix, null, null, desc, hora = hora)
            ok(s.movimentacoes.criar(nova("Sem hora 1", null)))
            ok(s.movimentacoes.criar(nova("Manhã", LocalTime.of(8, 0))))
            ok(s.movimentacoes.criar(nova("Noite", LocalTime.of(19, 40))))
            ok(s.movimentacoes.criar(nova("Sem hora 2", null)))
            ok(s.movimentacoes.criar(nova("Tarde", LocalTime.of(14, 32))))
            val doDia = s.movimentacoes.observar().first().filter { it.data == dia }.map { it.descricao }
            assertEquals(listOf("Noite", "Tarde", "Manhã", "Sem hora 2", "Sem hora 1"), doDia)
            // A mesma ordem pela regra do domínio (usada no PC e no CSV).
            val embaralhado = s.movimentacoes.observar().first().filter { it.data == dia }.shuffled(java.util.Random(7))
            assertEquals(listOf("Noite", "Tarde", "Manhã"), embaralhado.sortedWith(Horas.ordemNoDia { it.hora }).take(3).map { it.descricao })
        } finally {
            banco.close()
        }
    }
}
