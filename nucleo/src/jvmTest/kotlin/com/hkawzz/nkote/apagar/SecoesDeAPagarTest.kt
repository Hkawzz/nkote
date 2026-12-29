package com.hkawzz.nkote.apagar

import com.hkawzz.nkote.dados.AberturaDeBackup
import com.hkawzz.nkote.dados.FixaEscolhida
import com.hkawzz.nkote.dados.NovaCompra
import com.hkawzz.nkote.dados.NovoEmprestimo
import com.hkawzz.nkote.dados.RelogioDeTeste
import com.hkawzz.nkote.dados.ServicosDoNucleo
import com.hkawzz.nkote.dados.carregarVisoes
import com.hkawzz.nkote.dados.ok
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.ClassificacaoDiferenca
import com.hkawzz.nkote.dominio.ContaFixa
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.Obrigacao
import com.hkawzz.nkote.dominio.OrigemObrigacao
import com.hkawzz.nkote.dominio.PrepararMes
import com.hkawzz.nkote.dominio.TipoEmprestimo
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** v1.0.0 (regra 7.6, ADR 0026): as seções de A pagar e a revisão do Preparar. Hoje = 28/12/2026. Valores fictícios. */
class SecoesDeAPagarTest {
    private val hoje = LocalDate.of(2026, 12, 28)
    private val banco = AberturaDeBackup.bancoEmMemoria()
    private val s = ServicosDoNucleo(banco, RelogioDeTeste(dia = hoje))
    private val nov = YearMonth.of(2026, 11)
    private val dez = YearMonth.of(2026, 12)
    private val jan = YearMonth.of(2027, 1)
    private val fev = YearMonth.of(2027, 2)
    private lateinit var pix: String

    @Before fun abrir() = runBlocking {
        s.categorias.garantirCategoriasIniciais()
        pix = ok(s.contas.criar(Conta("", "Pix", Natureza.PROPRIO, null, 1_000_000, LocalDate.of(2026, 9, 1))))
    }

    @After fun fechar() = banco.close()

    private suspend fun avulsa(nome: String, valor: Long, vence: LocalDate?, mes: YearMonth) =
        ok(s.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, nome, valor, vence, mes)))

    private suspend fun lista(mes: YearMonth, dia: LocalDate = hoje) = montarAPagar(banco.carregarVisoes(s.relogio), mes, dia)
    private fun List<ItemAPagar>.nomes() = map { it.nome }

    /** Cada conta em aberto está em UMA seção, e as seções somam o "Falta pagar". */
    private fun conferir(l: ListaAPagar) {
        val todas = l.atrasadas + l.deAntesAVencer + l.deAntesSemVencimento + l.doMes
        assertEquals(todas.size, todas.map { it.id }.toSet().size)
        assertEquals(l.falta, todas.sumOf { it.restante })
        assertEquals(l.falta, l.revisao(emptyList()).total)
    }

    @Test
    fun `fevereiro visto em dezembro separa atrasada, a vencer, sem vencimento e do mes`() = runBlocking {
        avulsa("Conserto", 25_000, LocalDate.of(2026, 11, 15), nov)
        avulsa("Seguro", 30_000, LocalDate.of(2027, 1, 10), jan)
        avulsa("Presente", 8_000, null, dez)
        avulsa("Matrícula", 40_000, LocalDate.of(2027, 2, 5), fev)
        val l = lista(fev)
        assertEquals(listOf("Conserto"), l.atrasadas.nomes())
        assertEquals(listOf("Seguro"), l.deAntesAVencer.nomes())
        assertEquals(listOf("Presente"), l.deAntesSemVencimento.nomes())
        assertEquals(listOf("Matrícula"), l.doMes.nomes())
        assertEquals(103_000L, l.falta)
        assertEquals("15/11/2026 · venceu há 43 dias · novembro de 2026", textoDeAntes(l.atrasadas.single(), hoje))
        assertEquals("10/01/2027 · vence em 13 dias · janeiro de 2027", textoDeAntes(l.deAntesAVencer.single(), hoje))
        assertEquals("Sem vencimento · dezembro de 2026", textoDeAntes(l.deAntesSemVencimento.single(), hoje))
        conferir(l)
    }

    @Test
    fun `no dia do vencimento vence hoje, e so no dia seguinte esta atrasada`() = runBlocking {
        avulsa("Seguro", 30_000, LocalDate.of(2027, 1, 10), jan)
        val noDia = lista(fev, LocalDate.of(2027, 1, 10))
        assertEquals("10/01/2027 · vence hoje · janeiro de 2027", textoDeAntes(noDia.deAntesAVencer.single(), LocalDate.of(2027, 1, 10)))
        assertTrue(noDia.atrasadas.isEmpty())
        val depois = lista(fev, LocalDate.of(2027, 1, 11))
        assertTrue(depois.deAntesAVencer.isEmpty())
        assertEquals("10/01/2027 · venceu ontem · janeiro de 2027", textoDeAntes(depois.atrasadas.single(), LocalDate.of(2027, 1, 11)))
    }

    @Test
    fun `conta ja levada aparece pela situacao real, uma vez so, e a marcacao continua no banco`() = runBlocking {
        val atrasada = avulsa("Conserto", 25_000, LocalDate.of(2026, 11, 15), nov)
        val aVencer = avulsa("Seguro", 30_000, LocalDate.of(2027, 1, 10), jan)
        val semData = avulsa("Presente", 8_000, null, dez)
        assertEquals(3, ok(s.prepararMes.confirmar(fev, emptyList(), listOf(atrasada, aVencer, semData))).pendenciasLevadas)
        val l = lista(fev)
        assertEquals(listOf("Conserto"), l.atrasadas.nomes())
        assertEquals(listOf("Seguro"), l.deAntesAVencer.nomes())
        assertEquals(listOf("Presente"), l.deAntesSemVencimento.nomes())
        assertTrue(l.doMes.isEmpty())
        conferir(l)
        // O passo 3 mostra as três, separadas, mesmo já levadas.
        val antes = l.faltaDeAntes()
        assertEquals(listOf(1, 1, 1), listOf(antes.atrasadas.size, antes.aVencer.size, antes.semVencimento.size))
        assertEquals(63_000L, antes.total)
        // Paga, ela fica só no mês dela.
        ok(s.pagamentos.pagar(aVencer, pix, hoje, 30_000, null))
        assertFalse((lista(fev).pagas + lista(fev).aVencer).any { it.id == aVencer })
        assertEquals(listOf(aVencer), lista(jan).pagas.map { it.id })
        assertEquals(3, banco.backupDao().pendenciasLevadas().size)
    }

    @Test
    fun `virada do mes - a mesma conta muda de secao so pela data`() = runBlocking {
        avulsa("Internet", 9_000, LocalDate.of(2026, 12, 31), dez)
        // 28/12, vendo dezembro: é do mês. Vendo janeiro: vence antes de janeiro.
        assertEquals(listOf("Internet"), lista(dez).doMes.nomes())
        assertEquals(listOf("Internet"), lista(jan).deAntesAVencer.nomes())
        // 31/12: vence hoje, ainda não atrasou.
        assertEquals(listOf("Internet"), lista(jan, LocalDate.of(2026, 12, 31)).deAntesAVencer.nomes())
        // 01/01: atrasada nos dois meses.
        val primeiro = LocalDate.of(2027, 1, 1)
        assertEquals(listOf("Internet"), lista(jan, primeiro).atrasadas.nomes())
        assertEquals(listOf("Internet"), lista(dez, primeiro).atrasadas.nomes())
        conferir(lista(jan, primeiro))
    }

    @Test
    fun `a revisao separa contas, parcelas e o que falta de antes, e bate com Falta pagar depois de confirmar`() = runBlocking {
        val aluguel = ok(s.contasFixas.criar(ContaFixa("", "Aluguel", 100_000, 10)))
        val luz = ok(s.contasFixas.criar(ContaFixa("", "Luz", 15_000, 20)))
        val cartao = ok(s.contas.criar(Conta("", "Cartão", Natureza.CARTAO, null, 0, LocalDate.of(2026, 9, 1), diaFechamento = 5, diaVencimento = 12)))
        // Parcelas de 10.000 em dez (atrasada), jan (a vencer) e fev (do mês).
        ok(s.compras.registrar(NovaCompra(cartao, "Fone", null, LocalDate.of(2026, 11, 20), 30_000, 3, LocalDate.of(2026, 12, 12))))
        ok(s.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.RECEBIDO, null, "Banco Exemplo", "Pessoal", null, 20_000, LocalDate.of(2026, 12, 1), pix,
            listOf(LocalDate.of(2027, 1, 15) to 11_000, LocalDate.of(2027, 2, 15) to 11_000))))
        val levada = avulsa("Conserto", 25_000, LocalDate.of(2026, 11, 15), nov)
        ok(s.prepararMes.confirmar(fev, emptyList(), listOf(levada)))
        avulsa("Matrícula", 40_000, LocalDate.of(2027, 2, 5), fev)
        ok(s.pagamentos.pagar(levada, pix, hoje, 5_000, ClassificacaoDiferenca.PARCIAL)) // parcial: falta 20.000

        val r = lista(fev).revisao(listOf(100_000L, 18_000L))
        assertEquals(40_000L, r.contasJaNoMes)
        assertEquals(158_000L, r.contasDoMes)
        assertEquals(21_000L, r.parcelas)
        assertEquals(10_000L + 10_000 + 11_000 + 20_000, r.deAntes)
        assertEquals(230_000L, r.total)
        val v = banco.carregarVisoes(s.relogio)
        assertEquals(r.parcelas, PrepararMes.parcelasPrevistas(v.credito, v.emprestimos, fev, hoje).sumOf { it.valor })

        ok(s.prepararMes.confirmar(fev, listOf(FixaEscolhida(aluguel, 100_000), FixaEscolhida(luz, 18_000)), emptyList()))
        assertEquals(r.total, lista(fev).falta)
        assertEquals(1, banco.backupDao().pendenciasLevadas().size)
        conferir(lista(fev))
    }
}
