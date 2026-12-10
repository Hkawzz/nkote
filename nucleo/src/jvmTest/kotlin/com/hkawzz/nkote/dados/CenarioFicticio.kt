package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.ContaFixa
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.Objetivo
import com.hkawzz.nkote.dominio.Obrigacao
import com.hkawzz.nkote.dominio.OrigemObrigacao
import com.hkawzz.nkote.dominio.TipoBeneficio
import com.hkawzz.nkote.dominio.TipoEmprestimo
import com.hkawzz.nkote.dominio.TipoMovimentacao
import java.time.LocalDate
import java.time.YearMonth

/** Relógio previsível dos testes: cada chamada a [agora] avança 1 segundo. */
class RelogioDeTeste(
    private var t: Long = 1_796_126_400_000L,
    private val prefixo: String = "id",
    private val dia: LocalDate = LocalDate.of(2026, 12, 1),
) : Relogio {
    private var n = 0
    override fun agora(): Long = t.also { t += 1_000 }
    override fun hoje(): LocalDate = dia
    override fun novoId(): String = "$prefixo-${n++}"
}

fun <T> ok(r: Resultado<T>): T = when (r) {
    is Resultado.Sucesso -> r.valor
    is Resultado.Falha -> error(r.mensagem)
}

/**
 * Um banco fictício montado SÓ pelos serviços, passando por quase todas as operações que gravam:
 * criar, editar, arquivar, reordenar, excluir e desfazer; compras com juros, faturas, parcelas,
 * contas fixas, Preparar mês, empréstimos e caixinhas com partes. Valores fictícios.
 */
object CenarioFicticio {
    suspend fun montar(s: ServicosDoNucleo) {
        val dao = s.banco.sincronizacaoDao()
        s.categorias.garantirCategoriasIniciais()
        s.categorias.aplicarAparenciaSugerida()
        s.categorias.garantirJurosRecebidos()
        val ali = dao.categorias().first { it.nome == "Alimentação" }.id
        val pets = ok(s.categorias.criar("Pets"))
        ok(s.categorias.renomear(pets, "Pets e cia"))
        ok(s.categorias.mudarAparencia(pets, "pets", 0xFF22C55E))
        ok(s.categorias.arquivar(pets, true))
        ok(s.categorias.arquivar(pets, false))

        val inicio = LocalDate.of(2026, 9, 1)
        val pix = ok(s.contas.criar(Conta("", "Pix", Natureza.PROPRIO, null, 300_000, inicio)))
        val din = ok(s.contas.criar(Conta("", "Dinheiro", Natureza.PROPRIO, null, 40_000, inicio, icone = "dinheiro")))
        val va = ok(s.contas.criar(Conta("", "VA", Natureza.BENEFICIO, TipoBeneficio.VA, 60_000, inicio)))
        val cartao = ok(s.contas.criar(Conta("", "Cartão", Natureza.CARTAO, null, 0, inicio, limite = 500_000, diaFechamento = 5, diaVencimento = 12)))
        val loja = ok(s.contas.criar(Conta("", "Loja", Natureza.CREDIARIO, null, 0, inicio, diaVencimento = 20)))
        ok(s.contas.editar(s.contas.buscar(pix)!!.copy(nome = "Pix Banco", cor = 0xFF8B5CF6)))
        ok(s.contas.reordenar(listOf(din, pix, va)))
        val velha = ok(s.contas.criar(Conta("", "Velha", Natureza.PROPRIO, null, 0, inicio)))
        s.contas.excluir(velha)
        ok(s.contas.arquivar(va, true))
        ok(s.contas.arquivar(va, false))

        ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.ENTRADA, LocalDate.of(2026, 11, 5), 250_000, pix, null, null, "Salário")))
        val mercado = ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 11, 8), 12_345, pix, null, ali, "Mercado")))
        ok(s.movimentacoes.editar(s.movimentacoes.buscar(mercado)!!.copy(valor = 13_000, descricao = "Mercado do mês")))
        ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.TRANSFERENCIA, LocalDate.of(2026, 11, 9), 10_000, pix, din, null, "Saque")))
        val padaria = ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 11, 10), 1_500, din, null, ali, "Padaria")))
        ok(s.movimentacoes.excluir(padaria))
        ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 11, 11), 3_000, va, null, ali, "Almoço")))
        ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.AJUSTE, LocalDate.of(2026, 11, 12), -500, din, null, null, "Diferença do caixa")))

        // Cartão: compra com juros e pagamento da fatura (com desfazer).
        ok(s.compras.registrar(NovaCompra(cartao, "Fone", ali, LocalDate.of(2026, 10, 3), 30_000, 12, LocalDate.of(2026, 10, 12), valorParcela = 2_750)))
        ok(s.compras.registrar(NovaCompra(cartao, "Livro", null, LocalDate.of(2026, 10, 4), 6_000, 1, LocalDate.of(2026, 10, 12))))
        val erro = ok(s.compras.registrar(NovaCompra(cartao, "Errada", null, LocalDate.of(2026, 11, 1), 1_000, 1, LocalDate.of(2026, 11, 12))))
        ok(s.compras.excluir(erro))
        val t1 = ok(s.pagamentosCredito.pagarFatura(cartao, YearMonth.of(2026, 10), pix, LocalDate.of(2026, 10, 12), 8_750, null))
        ok(s.pagamentosCredito.desfazer(t1))
        ok(s.pagamentosCredito.pagarFatura(cartao, YearMonth.of(2026, 10), pix, LocalDate.of(2026, 10, 12), 8_750, null))

        // Crediário: compra parcelada e uma parcela paga.
        val sofa = ok(s.compras.registrar(NovaCompra(loja, "Sofá", null, LocalDate.of(2026, 10, 1), 20_000, 2, LocalDate.of(2026, 11, 20))))
        val parcela1 = dao.obrigacoes().filter { it.compraId == sofa }.minBy { it.numeroParcela ?: 0 }.id
        ok(s.pagamentosCredito.pagarParcela(parcela1, pix, LocalDate.of(2026, 11, 20), 10_000, null))

        // Contas fixas, avulsas e Preparar mês.
        val luz = ok(s.contasFixas.criar(ContaFixa("", "Luz", 10_000, 10)))
        ok(s.contasFixas.editar(s.contasFixas.buscar(luz)!!.copy(valorPadrao = 11_000)))
        ok(s.obrigacoes.lancarFixas(YearMonth.of(2026, 11), listOf(luz)))
        val luzNov = dao.obrigacoes().first { it.contaFixaId == luz && it.mesReferencia == "2026-11" }.id
        ok(s.pagamentos.pagar(luzNov, pix, LocalDate.of(2026, 11, 10), 11_000, null))
        val conserto = ok(s.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Conserto", 25_000, LocalDate.of(2026, 11, 15), YearMonth.of(2026, 11))))
        ok(s.obrigacoes.editar(s.obrigacoes.buscar(conserto)!!.copy(valorPrevisto = 26_000)))
        val duplicada = ok(s.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Duplicada", 1_000, LocalDate.of(2026, 11, 16), YearMonth.of(2026, 11))))
        ok(s.obrigacoes.excluir(duplicada))
        ok(s.prepararMes.confirmar(YearMonth.of(2026, 12), listOf(FixaEscolhida(luz, 11_000)), listOf(conserto)))
        ok(s.contasFixas.arquivar(luz, true))

        // Empréstimos.
        ok(s.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.RECEBIDO, null, "Banco Exemplo", "Pessoal", null, 100_000, LocalDate.of(2026, 10, 1), pix, listOf(LocalDate.of(2026, 11, 10) to 55_000, LocalDate.of(2026, 12, 10) to 55_000))))
        val ajuda = ok(s.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.CONCEDIDO, null, "Fulano", "Ajuda", null, 20_000, LocalDate.of(2026, 11, 2), pix, listOf(LocalDate.of(2026, 11, 25) to 10_000, LocalDate.of(2026, 12, 25) to 12_000))))
        val parcelaAjuda = dao.obrigacoes().filter { it.emprestimoId == ajuda }.minBy { it.vencimento ?: "" }.id
        ok(s.pagamentosCredito.receberParcela(parcelaAjuda, pix, LocalDate.of(2026, 11, 25), 10_000, null))
        val errado = ok(s.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.CONCEDIDO, null, "Ciclano", "Engano", null, 5_000, LocalDate.of(2026, 11, 3), pix, listOf(LocalDate.of(2026, 12, 3) to 5_000))))
        ok(s.emprestimos.excluir(errado))

        // Caixinhas com partes.
        val viagem = ok(s.objetivos.criar(Objetivo("", "Viagem", meta = 100_000)))
        ok(s.objetivos.editar(s.banco.objetivoDao().buscar(viagem)!!.paraDominio().copy(meta = 120_000)))
        ok(s.objetivos.guardar(viagem, din, 20_000, LocalDate.of(2026, 11, 20)))
        val guardadoErrado = ok(s.objetivos.guardar(viagem, pix, 5_000, LocalDate.of(2026, 11, 20)))
        ok(s.objetivos.desfazer(guardadoErrado))
        ok(s.objetivos.guardar(viagem, pix, 30_000, LocalDate.of(2026, 11, 21)))
        ok(s.objetivos.rendimento(viagem, 300, LocalDate.of(2026, 11, 30)))
        ok(s.objetivos.moverEntrePartes(viagem, din, pix, 10_000, LocalDate.of(2026, 11, 30)))
        ok(s.objetivos.retirar(viagem, din, 2_000, LocalDate.of(2026, 12, 1)))
        val reserva = ok(s.objetivos.criar(Objetivo("", "Reserva")))
        ok(s.objetivos.mover(viagem, reserva, 5_000, LocalDate.of(2026, 12, 1)))
        ok(s.objetivos.concluir(reserva, true))
        ok(s.objetivos.concluir(reserva, false))
        val vazia = ok(s.objetivos.criar(Objetivo("", "Vazia")))
        ok(s.objetivos.excluir(vazia))
    }
}
