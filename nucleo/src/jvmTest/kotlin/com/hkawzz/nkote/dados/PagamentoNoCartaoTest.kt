package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Analises
import com.hkawzz.nkote.dominio.CategoriasDoSistema
import com.hkawzz.nkote.dominio.ClassificacaoDiferenca
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.Periodo
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * v1.0.0 (itens 11 e 12, ADR 0058): compras de faturas diferentes num pagamento só, e o valor
 * diferente do esperado no cartão (parcial, desconto, acréscimo). Valores fictícios; hoje = 01/12/2026.
 */
class PagamentoNoCartaoTest {
    private val banco = AberturaDeBackup.bancoEmMemoria()
    private val s = ServicosDoNucleo(banco, RelogioDeTeste())
    private val hoje = LocalDate.of(2026, 12, 1)
    private val jan = YearMonth.of(2027, 1)
    private val fev = YearMonth.of(2027, 2)
    private lateinit var pix: String
    private lateinit var cartao: String

    @Before fun abrir() = runBlocking {
        s.categorias.garantirCategoriasIniciais()
        val inicio = LocalDate.of(2026, 10, 1)
        pix = ok(s.contas.criar(Conta("", "Pix", Natureza.PROPRIO, null, 300_000, inicio)))
        cartao = ok(s.contas.criar(Conta("", "Cartão", Natureza.CARTAO, null, 0, inicio, limite = 900_000, diaFechamento = 5, diaVencimento = 12)))
    }

    @After fun fechar() = banco.close()

    // ------------------------------------------------------------------ ajudantes

    /** Compra de 1 parcela na fatura de [mes]; com [parcela] maior que [valor], a diferença são juros. */
    private suspend fun comprar(nome: String, valor: Long, mes: YearMonth, parcela: Long? = null): String {
        val c = ok(s.compras.registrar(NovaCompra(cartao, nome, null, hoje, valor, 1, mes.atDay(12), valorParcela = parcela)))
        return banco.obrigacaoDao().daCompra(c).single().id
    }

    /** O exemplo do briefing: parcela de R$ 100,00 = R$ 90,00 da compra + R$ 10,00 de juros. */
    private suspend fun comJuros(nome: String, mes: YearMonth) = comprar(nome, 9_000, mes, parcela = 10_000)

    private suspend fun visao() = banco.carregarVisoes(s.relogio)
    private suspend fun credito() = visao().credito
    private suspend fun fatura(mes: YearMonth) = credito().fatura(cartao, mes, hoje)!!
    private suspend fun restante(parcela: String) = credito().situacaoDaParcela(parcela, hoje)!!.restante
    private suspend fun quitada(parcela: String) = credito().situacaoDaParcela(parcela, hoje)!!.status == StatusObrigacao.QUITADA
    private suspend fun movs(): List<Movimentacao> = visao().financeira.movimentacoes
    private suspend fun ajustesNoCartao() = movs().filter { it.tipo == TipoMovimentacao.AJUSTE && it.contaId == cartao }.map { it.valor }
    private suspend fun encargos(): List<Long> {
        val cat = banco.categoriaDao().buscarPorCodigo(CategoriasDoSistema.ENCARGOS_FINANCEIROS)!!.id
        return movs().filter { it.categoriaId == cat }.map { it.valor }
    }
    private suspend fun descontos() = credito().let { Analises.descontosObtidos(it.ajustes, it.pagamentos, movs(), Periodo(YearMonth.of(2026, 12), YearMonth.of(2026, 12))) }
    private suspend fun fecha() = credito().let { v ->
        assertTrue("Devido ${v.devido(cartao)} = restante ${v.restanteEmAberto(cartao, hoje)} - juros ${v.jurosAPagar(cartao, hoje)}", v.invarianteFecha(cartao, hoje))
    }

    /** Tudo o que conta para a pessoa: se dois retratos são iguais, "Desfazer" voltou tudo. */
    private suspend fun retrato(): List<Any?> {
        val v = visao()
        return listOf(
            v.financeira.saldo(pix), v.credito.devido(cartao), v.credito.faturas(cartao, hoje), v.financeira.movimentacoes.toSet(),
            v.credito.pagamentos.toSet(), v.credito.ajustes.toSet(), v.credito.pagamentosFatura.toSet(),
        )
    }

    private suspend fun pagar(parcelas: List<String>, valor: Long? = null, dif: ClassificacaoDiferenca? = null, porCompra: Map<String, Long> = emptyMap()) =
        s.pagamentosCredito.pagarCompras(cartao, parcelas, pix, hoje, valor, dif, porCompra)

    private suspend fun recusado(r: Resultado<String>, antes: List<Any?>): String {
        assertTrue("devia recusar", r is Resultado.Falha)
        assertEquals("nada foi gravado", antes, retrato())
        return (r as Resultado.Falha).mensagem
    }

    // ------------------------------------------------------------------ item 11

    @Test fun `duas compras de faturas diferentes numa transferencia so, e desfazer desfaz tudo`(): Unit = runBlocking {
        val a = comprar("Tênis", 12_000, jan)
        val outra = comprar("Mochila", 5_000, jan)
        val b = comJuros("Fone", fev)
        val antes = retrato()
        val t = ok(pagar(listOf(b, a)))
        assertEquals(listOf(22_000L), movs().filter { it.tipo == TipoMovimentacao.TRANSFERENCIA }.map { it.valor })
        assertEquals(setOf(a to 12_000L, b to 10_000L), credito().pagamentos.filter { it.movimentacaoId == t }.map { it.obrigacaoId to it.valor }.toSet())
        assertTrue(quitada(a)); assertTrue(quitada(b)); assertEquals(5_000L, restante(outra))
        assertEquals(5_000L, fatura(jan).restante); assertEquals(0L, fatura(fev).restante)
        assertEquals(listOf(1_000L), encargos())
        assertEquals(300_000L - 22_000, visao().financeira.saldo(pix))
        fecha()
        ok(s.pagamentosCredito.desfazer(t))
        assertEquals(antes, retrato())
    }

    @Test fun `a trava dos abatimentos e por fatura, diz o mes e nao grava nada`(): Unit = runBlocking {
        val a = comprar("Tênis", 10_000, jan)
        val b = comprar("Fone", 10_000, fev)
        ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, 4_000, null))
        val msg = recusado(pagar(listOf(b, a)), retrato())
        assertTrue(msg, "01/2027" in msg && "R$ 40,00" in msg && "R$ 60,00" in msg)
        // Fevereiro não tem abatimento: sozinha, passa. E a de janeiro cabe em parte.
        ok(pagar(listOf(b)))
        ok(pagar(listOf(a), 6_000, ClassificacaoDiferenca.PARCIAL))
        assertEquals(0L, credito().devido(cartao))
        assertEquals(StatusObrigacao.QUITADA, fatura(jan).status)
        fecha()
    }

    @Test fun `compra ja paga, de outro cartao ou desconhecida e recusada`(): Unit = runBlocking {
        val a = comprar("Tênis", 10_000, jan)
        val outro = ok(s.contas.criar(Conta("", "Outro", Natureza.CARTAO, null, 0, LocalDate.of(2026, 10, 1), diaFechamento = 5, diaVencimento = 12)))
        val c = ok(s.compras.registrar(NovaCompra(outro, "Livro", null, hoje, 3_000, 1, jan.atDay(12))))
        val doOutro = banco.obrigacaoDao().daCompra(c).single().id
        recusado(pagar(listOf(a, doOutro)), retrato())
        recusado(pagar(emptyList()), retrato())
        ok(pagar(listOf(a)))
        recusado(pagar(listOf(a)), retrato())
    }

    // ------------------------------------------------------------------ item 12: uma compra

    @Test fun `desconto menor que os juros - exemplo de 94`(): Unit = runBlocking {
        val p = comJuros("Fone", jan)
        assertEquals(9_000L, credito().devido(cartao))
        val antes = retrato()
        val t = ok(pagar(listOf(p), 9_400, ClassificacaoDiferenca.DESCONTO))
        assertEquals(9_400L, movs().single { it.id == t }.valor)
        assertEquals(listOf(400L), encargos())
        assertEquals(emptyList<Long>(), ajustesNoCartao())
        assertEquals(0L, credito().devido(cartao))
        assertTrue(quitada(p)); assertEquals(600L, descontos())
        assertEquals("nunca é receita", 0, movs().count { it.tipo == TipoMovimentacao.ENTRADA })
        fecha()
        ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
    }

    @Test fun `desconto maior que os juros - exemplo de 88`(): Unit = runBlocking {
        val p = comJuros("Fone", jan)
        val antes = retrato()
        val t = ok(pagar(listOf(p), 8_800, ClassificacaoDiferenca.DESCONTO))
        assertEquals(8_800L, movs().single { it.id == t }.valor)
        assertEquals(emptyList<Long>(), encargos())
        assertEquals(listOf(200L), ajustesNoCartao())
        assertEquals(0L, credito().devido(cartao))
        assertTrue(quitada(p)); assertEquals(1_200L, descontos())
        fecha()
        ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
    }

    @Test fun `os mesmos exemplos em Um valor`(): Unit = runBlocking {
        for ((valor, juros, ajuste) in listOf(Triple(9_400L, listOf(400L), emptyList()), Triple(8_800L, emptyList<Long>(), listOf(200L)))) {
            val antes = retrato()
            val p = comJuros("Fone $valor", jan)
            val comCompra = retrato()
            val t = ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, valor, ClassificacaoDiferenca.DESCONTO))
            assertEquals(juros, encargos()); assertEquals(ajuste, ajustesNoCartao())
            assertTrue(quitada(p)); assertEquals(0L, credito().devido(cartao)); assertEquals(10_000 - valor, descontos())
            fecha()
            ok(s.pagamentosCredito.desfazer(t)); assertEquals(comCompra, retrato())
            ok(s.compras.excluir(credito().compras.single().id))
            assertEquals(antes, retrato())
        }
    }

    @Test fun `parcial de uma compra deixa o resto nela, sem abatimento geral`(): Unit = runBlocking {
        val p = comJuros("Fone", jan)
        val outra = comprar("Mochila", 5_000, jan)
        val antes = retrato()
        val t = ok(pagar(listOf(p), 4_000, ClassificacaoDiferenca.PARCIAL))
        assertEquals(6_000L, restante(p)); assertEquals(5_000L, restante(outra))
        assertTrue(credito().pagamentosFatura.isEmpty())
        assertEquals("juros na proporção", listOf(400L), encargos())
        assertEquals(0L, descontos())
        fecha()
        val t2 = ok(pagar(listOf(p)))
        assertTrue(quitada(p)); assertEquals(1_000L, encargos().sum()); fecha()
        ok(s.pagamentosCredito.desfazer(t2)); ok(s.pagamentosCredito.desfazer(t))
        assertEquals(antes, retrato())
    }

    @Test fun `valor a mais numa compra vira encargo`(): Unit = runBlocking {
        val p = comprar("Tênis", 10_000, jan)
        val antes = retrato()
        val t = ok(pagar(listOf(p), 10_700, ClassificacaoDiferenca.MULTA))
        assertEquals(listOf(700L), encargos()); assertEquals(0L, credito().devido(cartao)); assertTrue(quitada(p)); fecha()
        ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
    }

    @Test fun `diferenca sem resposta, com a resposta errada ou valor zero e recusada`(): Unit = runBlocking {
        val p = comprar("Tênis", 10_000, jan)
        val antes = retrato()
        recusado(pagar(listOf(p), 9_000), antes)
        recusado(pagar(listOf(p), 9_000, ClassificacaoDiferenca.JUROS), antes)
        recusado(pagar(listOf(p), 11_000), antes)
        recusado(pagar(listOf(p), 11_000, ClassificacaoDiferenca.DESCONTO), antes)
        recusado(pagar(listOf(p), 0, ClassificacaoDiferenca.DESCONTO), antes)
    }

    // ------------------------------------------------------------------ item 12: várias compras

    @Test fun `desconto em varias compras divide na proporcao e a ultima fecha os centavos`(): Unit = runBlocking {
        val a = comprar("A", 3_333, jan); val b = comprar("B", 3_333, jan); val c = comprar("C", 3_334, fev)
        val antes = retrato()
        val t = ok(pagar(listOf(a, b, c), 9_900, ClassificacaoDiferenca.DESCONTO))
        val ajustes = credito().ajustes.associate { it.obrigacaoId to it.valor }
        assertEquals(mapOf(a to 33L, b to 33L, c to 34L), ajustes)
        assertEquals(9_900L, credito().pagamentos.filter { it.movimentacaoId == t }.sumOf { it.valor })
        assertTrue(quitada(a) && quitada(b) && quitada(c)); assertEquals(0L, credito().devido(cartao)); assertEquals(100L, descontos())
        fecha()
        ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
    }

    @Test fun `parcial e valor a mais em varias compras de faturas diferentes`(): Unit = runBlocking {
        val a = comJuros("A", jan); val b = comprar("B", 30_000, fev)
        val antes = retrato()
        val t = ok(pagar(listOf(a, b), 20_000, ClassificacaoDiferenca.PARCIAL))
        assertEquals(5_000L, restante(a)); assertEquals(15_000L, restante(b))
        assertTrue(credito().pagamentosFatura.isEmpty()); fecha()
        val meio = retrato()
        val t2 = ok(pagar(listOf(a, b), 20_400, ClassificacaoDiferenca.JUROS))
        assertEquals(0L, credito().devido(cartao)); fecha()
        ok(s.pagamentosCredito.desfazer(t2)); assertEquals(meio, retrato())
        ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
    }

    @Test fun `o dono corrige o valor de cada compra e a soma tem de bater`(): Unit = runBlocking {
        val a = comprar("A", 10_000, jan); val b = comprar("B", 10_000, fev)
        val antes = retrato()
        recusado(pagar(listOf(a, b), 18_000, ClassificacaoDiferenca.DESCONTO, mapOf(a to 9_000L, b to 8_000L)), antes)
        // Pagou menos no total: nenhuma compra pode ter recebido mais que o restante dela.
        recusado(pagar(listOf(a, b), 18_000, ClassificacaoDiferenca.DESCONTO, mapOf(a to 11_000L, b to 7_000L)), antes)
        // Mesmo com a soma igual ao total marcado, trocar valor entre compras não vale.
        recusado(pagar(listOf(a, b), 20_000, null, mapOf(a to 11_000L, b to 9_000L)), antes)
        recusado(pagar(listOf(a, b), 10_000, ClassificacaoDiferenca.PARCIAL, mapOf(a to 10_000L, b to 0L)), antes)
        ok(pagar(listOf(a, b), 18_000, ClassificacaoDiferenca.PARCIAL, mapOf(a to 10_000L, b to 8_000L)))
        assertTrue(quitada(a)); assertEquals(2_000L, restante(b)); fecha()
    }

    // ------------------------------------------------------------------ item 12: Um valor

    @Test fun `desconto em Um valor quita a fatura aberta e as anteriores`(): Unit = runBlocking {
        val a = comJuros("A", jan); val b = comprar("B", 10_000, fev); val depois = comprar("C", 7_000, fev.plusMonths(1))
        val antes = retrato()
        val t = ok(s.pagamentosCredito.pagarFatura(cartao, fev, pix, hoje, 19_000, ClassificacaoDiferenca.OUTRO_ABATIMENTO))
        assertTrue(quitada(a) && quitada(b)); assertEquals(7_000L, restante(depois))
        assertEquals(7_000L, credito().devido(cartao)); assertEquals(1_000L, descontos())
        assertTrue(credito().pagamentosFatura.isEmpty()); fecha()
        ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
    }

    @Test fun `sem classificacao ou parcial, Um valor continua sendo abatimento geral`(): Unit = runBlocking {
        for (dif in listOf(null, ClassificacaoDiferenca.PARCIAL)) {
            val a = comprar("A", 10_000, jan)
            val t = ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, 4_000, dif))
            assertEquals(listOf(4_000L), credito().pagamentosFatura.map { it.valor })
            assertEquals(6_000L, fatura(jan).restante); assertEquals(10_000L, restante(a)); fecha()
            ok(s.pagamentosCredito.desfazer(t)); ok(s.compras.excluir(credito().compras.single().id))
        }
    }

    // ------------------------------------------------------------------ fatura com abatimento geral

    @Test fun `desconto em Um valor numa fatura que ja tem abatimento geral`(): Unit = runBlocking {
        comJuros("A", jan); comJuros("B", jan); comprar("C", 1_000, jan)
        ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, 7_777, null)); fecha()
        val antes = retrato()
        val falta = fatura(jan).restante
        val t = ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, falta - 1_500, ClassificacaoDiferenca.DESCONTO))
        assertEquals(StatusObrigacao.QUITADA, fatura(jan).status)
        assertEquals(0L, credito().devido(cartao)); assertEquals(1_500L, descontos()); fecha()
        ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
    }

    /** Os juros que ficam na fatura nunca passam do que falta nela (senão o devido ficaria negativo). */
    @Test fun `compra escolhida numa fatura com abatimento geral mantem os juros coerentes`(): Unit = runBlocking {
        val a = comprar("Sem juros", 10_000, jan)
        comprar("Quase só juros", 1_000, jan, parcela = 10_000)
        ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, 5_000, null)); fecha()
        val antes = retrato()
        for ((valor, dif) in listOf(10_000L to null, 9_000L to ClassificacaoDiferenca.DESCONTO, 9_000L to ClassificacaoDiferenca.PARCIAL, 10_500L to ClassificacaoDiferenca.JUROS)) {
            val t = ok(pagar(listOf(a), valor, dif)); fecha()
            assertTrue(credito().devido(cartao) >= 0)
            ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
        }
    }

    @Test fun `muitas combinacoes - a conta sempre fecha e desfazer volta ao comeco`(): Unit = runBlocking {
        val ps = listOf(comJuros("A", jan), comprar("B", 3_333, jan), comprar("C", 777, jan, parcela = 1_001), comJuros("D", fev), comprar("E", 1, fev))
        val inicial = retrato()
        for (geral in listOf(0L, 2_345L)) {
            val g = if (geral > 0) ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, geral, null)) else null
            val antes = retrato()
            for (grupo in listOf(listOf(0), listOf(0, 3), listOf(1, 2, 3, 4), listOf(2, 4))) {
                val escolhidas = grupo.map { ps[it] }
                val total = escolhidas.sumOf { restante(it) }
                for ((valor, dif) in listOf(total to null, total - 1 to ClassificacaoDiferenca.DESCONTO, total / 2 to ClassificacaoDiferenca.DESCONTO,
                    grupo.size.toLong() to ClassificacaoDiferenca.DESCONTO, total / 3 to ClassificacaoDiferenca.PARCIAL, total + 7 to ClassificacaoDiferenca.IOF)) {
                    val t = ok(pagar(escolhidas, valor, dif)); fecha()
                    ok(s.pagamentosCredito.desfazer(t)); assertEquals(antes, retrato())
                }
            }
            g?.let { ok(s.pagamentosCredito.desfazer(it)) }
        }
        assertEquals(inicial, retrato())
    }
}
