package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.CategoriasDoSistema
import com.hkawzz.nkote.dominio.ClassificacaoDiferenca
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Emprestimos
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.TipoEmprestimo
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/**
 * v1.0.0 (ADR 0059): desfazer pagamentos em QUALQUER ordem. A conta fecha depois de cada passo
 * (Devido = restante das faturas − juros a pagar) e, sem pagamento nenhum, tudo volta ao começo.
 * Valores fictícios; hoje = 01/12/2026.
 */
class DesfazerForaDeOrdemTest {
    private val banco = AberturaDeBackup.bancoEmMemoria()
    private val s = ServicosDoNucleo(banco, RelogioDeTeste())
    private val hoje = LocalDate.of(2026, 12, 1)
    private val jan = YearMonth.of(2027, 1)
    private lateinit var pix: String
    private lateinit var cartao: String
    private lateinit var loja: String

    @Before fun abrir() = runBlocking {
        s.categorias.garantirCategoriasIniciais()
        val inicio = LocalDate.of(2026, 10, 1)
        pix = ok(s.contas.criar(Conta("", "Pix", Natureza.PROPRIO, null, 50_000_000, inicio)))
        cartao = ok(s.contas.criar(Conta("", "Cartão", Natureza.CARTAO, null, 0, inicio, diaFechamento = 5, diaVencimento = 12)))
        loja = ok(s.contas.criar(Conta("", "Loja", Natureza.CREDIARIO, null, 0, inicio, diaVencimento = 12)))
    }

    @After fun fechar() = banco.close()

    /** Uma compra em [n] parcelas; com [parcela], a diferença para [valor] são juros. Devolve as parcelas. */
    private suspend fun comprar(conta: String, nome: String, valor: Long, mes: YearMonth, parcela: Long? = null, n: Int = 1): List<String> {
        val c = ok(s.compras.registrar(NovaCompra(conta, nome, null, hoje, valor, n, mes.atDay(12), valorParcela = parcela)))
        return banco.obrigacaoDao().daCompra(c).sortedBy { it.numeroParcela }.map { it.id }
    }

    private suspend fun credito() = banco.carregarVisoes(s.relogio).credito
    private suspend fun encargos(): Long {
        val cat = banco.categoriaDao().buscarPorCodigo(CategoriasDoSistema.ENCARGOS_FINANCEIROS)!!.id
        return banco.carregarVisoes(s.relogio).financeira.movimentacoes.filter { it.categoriaId == cat }.sumOf { it.valor }
    }

    private suspend fun fecha(passo: String) {
        val v = banco.carregarVisoes(s.relogio)
        for (c in listOf(cartao, loja)) v.credito.let {
            assertTrue("$passo: devido ${it.devido(c)}, restante ${it.restanteEmAberto(c, hoje)}, juros ${it.jurosAPagar(c, hoje)}", it.invarianteFecha(c, hoje))
            assertEquals("$passo: juros sem lugar", emptyMap<YearMonth, Any>(), it.jurosSemLugar(c, hoje))
        }
        for (e in v.emprestimos.emprestimos) assertTrue("$passo: empréstimo ${v.emprestimos.situacao(e.id, hoje)}", v.emprestimos.invarianteDaConta(e.contaId, hoje))
    }

    private suspend fun retrato(): List<Any?> = banco.carregarVisoes(s.relogio).let { v ->
        listOf(
            v.financeira.saldo(pix), v.financeira.movimentacoes.toSet(), v.credito.pagamentos.toSet(), v.credito.ajustes.toSet(), v.credito.pagamentosFatura.toSet(),
            v.credito.faturas(cartao, hoje), v.credito.faturas(loja, hoje), v.credito.devido(cartao), v.credito.devido(loja),
            v.emprestimos.emprestimos.map { v.emprestimos.situacao(it.id, hoje) },
        )
    }

    private suspend fun desfazer(t: String) = ok(s.pagamentosCredito.desfazer(t))

    // ------------------------------------------------------------------ os casos, um a um

    /** O defeito relatado: o cartão devia R$ 97,50 e a fatura mostrava R$ 100,00. */
    @Test fun `parcial da fatura desfeito depois de pagar a compra com juros`(): Unit = runBlocking {
        comprar(cartao, "Sem juros", 10_000, jan)
        val b = comprar(cartao, "Com juros", 9_000, jan, parcela = 10_000).single()
        val antes = retrato()
        val geral = ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, 5_000, null))
        val compra = ok(s.pagamentosCredito.pagarCompras(cartao, listOf(b), pix, hoje.plusDays(2)))
        fecha("os dois pagos")
        desfazer(geral)
        fecha("sem o parcial")
        credito().let {
            assertEquals(10_000L, it.restanteEmAberto(cartao, hoje)); assertEquals(10_000L, it.devido(cartao)); assertEquals(0L, it.jurosAPagar(cartao, hoje))
        }
        assertEquals("a compra paga inteira pagou os R$ 10,00 de juros dela", 1_000L, encargos())
        // Os juros que passaram têm a data do pagamento que ficou com eles.
        val datas = credito().let { v -> v.ajustes.map { a -> v.movimentacoes.first { it.id == a.movimentacaoId }.data } }.toSet()
        assertEquals(setOf(hoje.plusDays(2)), datas)
        desfazer(compra)
        assertEquals(antes, retrato())
    }

    /** O desconto quita e consome juros; desfazer o parcial de antes não pode devolver os juros consumidos. */
    @Test fun `parcial da parcela desfeito depois do desconto, no cartao e no crediario`(): Unit = runBlocking {
        for (conta in listOf(cartao, loja)) for (desconto in listOf(300L, 500L, 900L)) {
            val p = comprar(conta, "Com juros $desconto", 9_000, jan, parcela = 10_000).single()
            val antes = retrato()
            suspend fun pagar(v: Long, c: ClassificacaoDiferenca) = ok(
                if (conta == cartao) s.pagamentosCredito.pagarCompras(conta, listOf(p), pix, hoje, v, c) else s.pagamentosCredito.pagarParcela(p, pix, hoje, v, c))
            val parcial = pagar(4_000, ClassificacaoDiferenca.PARCIAL)
            val quita = pagar(6_000 - desconto, ClassificacaoDiferenca.DESCONTO)
            fecha("pago"); desfazer(parcial); fecha("sem o parcial, desconto $desconto"); desfazer(quita)
            assertEquals(antes, retrato())
        }
    }

    /**
     * Dados que a versão antiga já deixou errados: o app mostra a diferença, mas um Desfazer de outro
     * pagamento não a corrige calado. Desfazer e pagar de novo a compra apontada acerta a conta.
     */
    @Test fun `diferenca deixada pela versao antiga continua a vista e nao e corrigida calada`(): Unit = runBlocking {
        val a = comprar(cartao, "Sem juros", 10_000, jan).single()
        val b = comprar(cartao, "Com juros", 9_000, jan, parcela = 10_000).single()
        val geral = ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, 5_000, null))
        val compra = ok(s.pagamentosCredito.pagarCompras(cartao, listOf(b), pix, hoje))
        // O que o Desfazer antigo gravava: tudo do parcial excluído, sem passar os juros adiante.
        for (x in banco.ajusteObrigacaoDao().validosTodos().filter { it.observacao == "geral:$geral" }) {
            banco.ajusteObrigacaoDao().atualizar(x.copy(excluidoEm = 1))
            banco.movimentacaoDao().atualizar(banco.movimentacaoDao().buscar(x.movimentacaoId!!)!!.copy(excluidoEm = 1))
        }
        for (g in banco.pagamentoFaturaDao().daMovimentacao(geral)) banco.pagamentoFaturaDao().atualizar(g.copy(excluidoEm = 1))
        banco.movimentacaoDao().atualizar(banco.movimentacaoDao().buscar(geral)!!.copy(excluidoEm = 1))
        suspend fun diferenca() = credito().let { it.restanteEmAberto(cartao, hoje) - it.jurosAPagar(cartao, hoje) - it.devido(cartao) }
        assertEquals(250L, diferenca())
        assertEquals("aponta a fatura, a compra e o valor", mapOf(jan to mapOf(b to 250L)), credito().jurosSemLugar(cartao, hoje))
        val antes = retrato()
        desfazer(ok(s.pagamentosCredito.pagarCompras(cartao, listOf(a), pix, hoje, 3_000, ClassificacaoDiferenca.PARCIAL)))
        assertEquals(antes, retrato()); assertEquals(250L, diferenca())
        desfazer(compra); fecha("desfeita a compra apontada")
        ok(s.pagamentosCredito.pagarCompras(cartao, listOf(b), pix, hoje)); fecha("paga de novo")
        assertEquals(1_000L, encargos())
    }

    /** Compra com juros feita antes do app: a 1ª parcela já paga, parte da 2ª e a última adiantada com desconto. */
    private suspend fun comprarAntes(conta: String): List<String> {
        val c = ok(s.compras.registrar(NovaCompra(
            conta, "Antiga", null, LocalDate.of(2026, 11, 1), 36_000, 4, jan.atDay(12), anteriorAoApp = true, parcelasJaPagas = 1,
            pagoEmParteDaSeguinte = 3_333, valorParcela = 10_000, antecipadas = listOf(Antecipada(4, 7_000)),
        )))
        return banco.obrigacaoDao().daCompra(c).sortedBy { it.numeroParcela }.map { it.id }
    }

    /**
     * A parcela paga antes do app tem juros que não são despesa, por regra: eles não esperam um
     * pagamento. Os juros que passam adiante têm de ficar na compra certa, não nela.
     */
    @Test fun `parcela paga antes do app na mesma fatura nao fica com os juros de outra compra`(): Unit = runBlocking {
        comprarAntes(cartao)
        comprar(cartao, "Sem juros", 10_000, jan)
        val b = comprar(cartao, "Com juros", 9_000, jan, parcela = 10_000).single()
        val antes = retrato()
        for (ordem in listOf(listOf(0, 1, 2), listOf(0, 2, 1), listOf(1, 0, 2), listOf(1, 2, 0), listOf(2, 0, 1), listOf(2, 1, 0))) {
            val feitos = listOf(
                ok(s.pagamentosCredito.pagarFatura(cartao, jan, pix, hoje, 5_000, null)),
                ok(s.pagamentosCredito.pagarCompras(cartao, listOf(b), pix, hoje, 4_000, ClassificacaoDiferenca.PARCIAL)),
                ok(s.pagamentosCredito.pagarCompras(cartao, listOf(b), pix, hoje.plusDays(1))),
            )
            fecha("os três pagos")
            for (i in ordem) { desfazer(feitos[i]); fecha("ordem $ordem, depois de desfazer o $i") }
            assertEquals("ordem $ordem", antes, retrato())
        }
    }

    // ------------------------------------------------------------------ muitas sequências

    // Mais parciais que o resto: é o parcial seguido de outro pagamento da mesma parcela que embaralha os juros.
    private val aMenos = listOf(ClassificacaoDiferenca.PARCIAL, ClassificacaoDiferenca.PARCIAL, ClassificacaoDiferenca.PARCIAL, ClassificacaoDiferenca.DESCONTO, ClassificacaoDiferenca.OUTRO_ABATIMENTO)
    private val aMais = listOf(ClassificacaoDiferenca.JUROS, ClassificacaoDiferenca.MULTA)

    /** Um valor sorteado para [falta], com a classificação que ele pede. */
    private fun sortear(r: Random, falta: Long, minimo: Long = 1): Pair<Long, ClassificacaoDiferenca?> = when (r.nextInt(8)) {
        0 -> falta to null
        1 -> falta + r.nextLong(1, 900) to aMais.random(r)
        else -> if (falta <= minimo) falta to null else r.nextLong(minimo, falta) to aMenos.random(r)
    }

    /**
     * Faz e desfaz pagamentos misturados: a conta tem de fechar a cada passo. [pagar] faz um
     * pagamento sorteado (ou devolve null, se não havia o que pagar). No fim, desfaz o que sobrou
     * em ordem embaralhada.
     */
    private suspend fun embaralhar(semente: Int, passos: Int, pagar: suspend (Random) -> Resultado<String>?): Int {
        val r = Random(semente)
        val inicio = retrato()
        val feitos = mutableListOf<String>()
        var pagos = 0
        for (i in 1..passos) {
            if (feitos.isNotEmpty() && r.nextInt(3) == 0) {
                desfazer(feitos.removeAt(r.nextInt(feitos.size))); fecha("semente $semente, passo $i, desfazer")
            } else when (val x = pagar(r)) {
                is Resultado.Sucesso -> { feitos += x.valor; pagos++; fecha("semente $semente, passo $i, pagar") }
                // Recusa vale (ex.: a trava dos abatimentos), desde que nada mude: a conta continua fechando.
                is Resultado.Falha -> fecha("semente $semente, passo $i, recusado")
                null -> Unit
            }
        }
        for (t in feitos.shuffled(r)) { desfazer(t); fecha("semente $semente, desfazendo no fim") }
        assertEquals("semente $semente: voltou ao começo", inicio, retrato())
        return pagos
    }

    @Test fun `cartao - pagamentos sorteados e desfeitos em qualquer ordem`(): Unit = runBlocking {
        comprar(cartao, "A", 27_000, jan, parcela = 10_000, n = 3) // 3 × R$ 100,00, com juros
        comprar(cartao, "B", 10_000, jan)
        comprar(cartao, "C", 1_000, jan, parcela = 9_000) // quase só juros
        comprar(cartao, "D", 6_667, jan.plusMonths(1), parcela = 3_501, n = 2)
        comprar(cartao, "E", 3, jan.plusMonths(1))
        val pagos = (1..60).sumOf { semente -> embaralhar(semente, 12) { r ->
            val v = credito()
            val abertas = v.faturas(cartao, hoje).filter { it.emAberto }
            if (abertas.isEmpty()) null
            else if (r.nextBoolean()) {
                val ate = abertas.random(r).mes
                val (valor, dif) = sortear(r, abertas.filter { it.mes <= ate }.sumOf { it.restante })
                s.pagamentosCredito.pagarFatura(cartao, ate, pix, hoje, valor, dif)
            } else {
                val escolhidas = abertas.flatMap { it.parcelas }.filter { it.restante > 0 }.shuffled(r).let { it.take(r.nextInt(1, it.size + 1)) }
                val (valor, dif) = sortear(r, escolhidas.sumOf { it.restante }, escolhidas.size.toLong())
                s.pagamentosCredito.pagarCompras(cartao, escolhidas.map { it.obrigacao.id }, pix, hoje, valor, dif)
            }
        } }
        assertTrue("$pagos pagamentos", pagos > 250)
    }

    @Test fun `crediario - pagamentos sorteados e desfeitos em qualquer ordem`(): Unit = runBlocking {
        val ps = comprar(loja, "Geladeira", 27_000, jan, parcela = 10_000, n = 3) + comprar(loja, "Rádio", 1_000, jan, parcela = 9_000)
        val pagos = (1..40).sumOf { semente -> embaralhar(semente, 14) { r ->
            val p = ps.take(2 + semente % 3).random(r)
            val falta = credito().situacaoDaParcela(p, hoje)!!.restante
            if (falta <= 0) null else sortear(r, falta).let { (valor, dif) -> s.pagamentosCredito.pagarParcela(p, pix, hoje, valor, dif) }
        } }
        assertTrue("$pagos pagamentos", pagos > 200)
    }

    @Test fun `emprestimos - recebido e concedido, pagamentos sorteados e desfeitos em qualquer ordem`(): Unit = runBlocking {
        for (tipo in TipoEmprestimo.entries) {
            val e = ok(s.emprestimos.registrar(NovoEmprestimo(tipo, null, "Pessoa $tipo", "Empréstimo", null, 30_000, hoje, pix, Emprestimos.parcelasAutomaticas(4, 9_001, hoje.plusMonths(1)))))
            val pagos = (1..30).sumOf { semente -> embaralhar(semente, 14) { r ->
                val p = banco.carregarVisoes(s.relogio).emprestimos.situacao(e, hoje)!!.parcelas.random(r)
                if (p.restante <= 0) null else sortear(r, p.restante).let { (valor, dif) ->
                    if (tipo == TipoEmprestimo.RECEBIDO) s.pagamentosCredito.pagarParcela(p.obrigacao.id, pix, hoje, valor, dif)
                    else s.pagamentosCredito.receberParcela(p.obrigacao.id, pix, hoje, valor, dif?.takeIf { it != ClassificacaoDiferenca.OUTRO_ABATIMENTO } ?: dif?.let { ClassificacaoDiferenca.DESCONTO })
                }
            } }
            assertTrue("$tipo: $pagos pagamentos", pagos > 150)
        }
    }

    @Test fun `com compra de antes do app - cartao e crediario, sorteados e desfeitos em qualquer ordem`(): Unit = runBlocking {
        comprarAntes(cartao)
        comprar(cartao, "A", 18_000, jan, parcela = 10_000, n = 2)
        comprar(cartao, "B", 5_000, jan, parcela = 9_000)
        val noCartao = (1..40).sumOf { semente -> embaralhar(semente, 12) { r ->
            val abertas = credito().faturas(cartao, hoje).filter { it.emAberto }
            if (abertas.isEmpty()) null
            else if (r.nextInt(3) == 0) {
                val ate = abertas.random(r).mes
                val (valor, dif) = sortear(r, abertas.filter { it.mes <= ate }.sumOf { it.restante })
                s.pagamentosCredito.pagarFatura(cartao, ate, pix, hoje, valor, dif)
            } else {
                val escolhidas = abertas.flatMap { it.parcelas }.filter { it.restante > 0 }.shuffled(r).let { it.take(r.nextInt(1, it.size + 1)) }
                val (valor, dif) = sortear(r, escolhidas.sumOf { it.restante }, escolhidas.size.toLong())
                s.pagamentosCredito.pagarCompras(cartao, escolhidas.map { it.obrigacao.id }, pix, hoje, valor, dif)
            }
        } }
        val ps = comprarAntes(loja) + comprar(loja, "Rádio", 1_000, jan, parcela = 9_000)
        val naLoja = (1..30).sumOf { semente -> embaralhar(semente, 14) { r ->
            val p = ps.random(r)
            val falta = credito().situacaoDaParcela(p, hoje)!!.restante
            if (falta <= 0) null else sortear(r, falta).let { (valor, dif) -> s.pagamentosCredito.pagarParcela(p, pix, hoje, valor, dif) }
        } }
        assertTrue("$noCartao no cartão, $naLoja no crediário", noCartao > 150 && naLoja > 100)
    }
}
