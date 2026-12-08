package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.Objetivo
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * v0.10 (etapa A, ADR 0039): os serviços de regra rodando na JVM (o mesmo código do celular),
 * com o banco da JVM: transações, a regra "sem saldo negativo" (R1), compra parcelada, fatura,
 * caixinha com partes e a auditoria. Valores fictícios.
 */
class ServicosNaJvmTest {
    private val banco = AberturaDeBackup.bancoEmMemoria()
    private val relogio = object : Relogio {
        private var t = 1_796_126_400_000L
        private var n = 0
        override fun agora(): Long = t.also { t += 1_000 }
        override fun hoje(): LocalDate = LocalDate.of(2026, 12, 1)
        override fun novoId(): String = "jvm-${n++}"
    }
    private val auditor = Auditor(banco.auditoriaDao(), relogio)

    @After fun fechar() = banco.close()

    private fun <T> ok(r: Resultado<T>): T = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }

    @Test
    fun `regras na JVM - R1, compra, fatura, caixinha e auditoria`() = runBlocking {
        CategoriaRepositorio(banco, auditor, relogio).garantirCategoriasIniciais()
        val contas = ContaRepositorio(banco, auditor, relogio)
        val movs = MovimentacaoRepositorio(banco, auditor, relogio)
        val pix = ok(contas.criar(Conta("", "Pix", Natureza.PROPRIO, null, 10_000, LocalDate.of(2026, 11, 1))))
        val cartao = ok(contas.criar(Conta("", "Cartão", Natureza.CARTAO, null, 0, LocalDate.of(2026, 11, 1), diaFechamento = 5, diaVencimento = 12)))
        // R1: sem cheque especial (a transação é desfeita inteira).
        assertTrue(movs.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 11, 20), 20_000, pix, null, null, "Grande")) is Resultado.Falha)
        ok(movs.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 11, 20), 1_000, pix, null, null, "Pequena")))
        // Compra no cartão e pagamento da fatura.
        ok(CompraServico(banco, auditor, relogio).registrar(NovaCompra(cartao, "Fone", null, LocalDate.of(2026, 10, 20), 3_000, 1, LocalDate.of(2026, 11, 12))))
        ok(PagamentoCreditoServico(banco, auditor, relogio).pagarFatura(cartao, YearMonth.of(2026, 11), pix, LocalDate.of(2026, 12, 1), 3_000, null))
        // Caixinha com partes.
        val objetivos = ObjetivoServico(banco, auditor, relogio)
        val viagem = ok(objetivos.criar(Objetivo("", "Viagem")))
        ok(objetivos.guardar(viagem, pix, 2_000, LocalDate.of(2026, 12, 1)))
        val v = banco.carregarVisoes(relogio)
        assertEquals(10_000L - 1_000 - 3_000 - 2_000, v.financeira.saldo(pix))
        assertEquals(0L, v.credito.devido(cartao))
        assertEquals(2_000L, v.financeira.objetivos.guardado(viagem))
        assertEquals(listOf(pix), v.financeira.objetivos.partesDe(viagem).map { it.contaId })
        assertTrue(banco.auditoriaDao().listarTodas().size > 5)
    }
}
