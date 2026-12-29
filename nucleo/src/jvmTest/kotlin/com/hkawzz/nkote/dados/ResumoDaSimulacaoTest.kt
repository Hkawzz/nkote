package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

/** v1.0.0 (item 7): o resumo de "Encerrar a simulação" e o "Salvar no app" uma vez só. Dados fictícios. */
class ResumoDaSimulacaoTest {
    @get:Rule val tmp = TemporaryFolder()
    private val relogio = RelogioDaSincronizacao(RelogioDeTeste(prefixo = "resumo"))
    private val real = AberturaDeBackup.bancoEmMemoria()
    private val sim = AberturaDeBackup.bancoEmMemoria()
    private val r = ServicosDoNucleo(real, relogio)
    private val s = ServicosDoNucleo(sim, relogio)
    private lateinit var ficha: FichaDaSimulacao
    private lateinit var pix: String
    private lateinit var cartao: String
    private lateinit var parado: String

    private fun <T> ok(x: Resultado<T>): T = when (x) { is Resultado.Sucesso -> x.valor; is Resultado.Falha -> error(x.mensagem) }
    private suspend fun despesa(valor: Long, descricao: String) =
        ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, relogio.hoje(), valor, pix, null, null, descricao)))
    private suspend fun ServicosDoNucleo.compra(conta: String, valor: Long, parcelas: Int, descricao: String) =
        ok(compras.registrar(NovaCompra(conta, descricao, null, relogio.hoje(), valor, parcelas, relogio.hoje().plusMonths(1))))

    @Before fun montar(): Unit = runBlocking {
        r.categorias.garantirCategoriasIniciais()
        pix = ok(r.contas.criar(Conta("", "Pix ficticio", Natureza.PROPRIO, null, 100_000, relogio.hoje())))
        cartao = ok(r.contas.criar(Conta("", "Cartao ficticio", Natureza.CARTAO, null, 0, relogio.hoje(), limite = 500_000, diaFechamento = 5, diaVencimento = 12)))
        parado = ok(r.contas.criar(Conta("", "Cartao parado", Natureza.CARTAO, null, 0, relogio.hoje(), limite = 500_000, diaFechamento = 5, diaVencimento = 12)))
        r.compra(cartao, 20_000, 2, "Tenis")
        r.compra(parado, 9_000, 1, "Livro")
        val bytes = ByteArrayOutputStream().also { BackupServico(real, relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria()).exportar(it, marcarComoUltimo = false) }.toByteArray()
        val bs = BackupServico(sim, relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria())
        bs.restaurar(bs.ler(bytes.inputStream()))
        ficha = FichaDaSimulacao(origem = FichaDaSimulacao.ORIGEM_AGORA, criadaEm = relogio.agora(), posicaoInicial = sim.sincronizacaoDao().ultimaPosicaoDaAuditoria())
    }

    @After fun fechar() { real.close(); sim.close() }

    @Test fun `mostra o que foi feito com valor e data, e o falta pagar so dos cartoes mexidos`(): Unit = runBlocking {
        s.compra(cartao, 300_000, 10, "Notebook")
        val cafe = despesa(700, "Cafe")
        ok(s.movimentacoes.editar(s.movimentacoes.buscar(cafe)!!.copy(valor = 900)))
        val engano = despesa(5_000, "Engano")
        ok(s.movimentacoes.excluir(engano))

        val x = AplicadorDaSimulacao(real, sim, relogio).resumo(ficha)
        assertEquals(
            listOf(FeitoNaSimulacao("Compra “Notebook” em 10 parcelas", 300_000, relogio.hoje()), FeitoNaSimulacao("Despesa “Cafe”", 900, relogio.hoje())),
            x.feitos,
        )
        assertEquals(listOf(CartaoNaSimulacao(cartao, "Cartao ficticio", 20_000, 320_000)), x.cartoes)
        assertEquals(numerosDe(real, relogio), x.antes)
        assertEquals(numerosDe(sim, relogio), x.depois)
    }

    @Test fun `pagar a fatura aparece uma vez e baixa o falta pagar`(): Unit = runBlocking {
        val f = sim.carregarVisoes(relogio).credito.faturas(cartao, relogio.hoje()).first()
        ok(s.pagamentosCredito.pagarFatura(cartao, f.mes, pix, relogio.hoje(), f.restante, null))
        val x = AplicadorDaSimulacao(real, sim, relogio).resumo(ficha)
        assertEquals(listOf(10_000L), x.feitos.map { it.valor })
        assertEquals(listOf(CartaoNaSimulacao(cartao, "Cartao ficticio", 20_000, 10_000)), x.cartoes)
    }

    @Test fun `mudar algo que ja existia aparece como edicao ou exclusao`(): Unit = runBlocking {
        ok(s.contas.editar(s.contas.buscar(pix)!!.copy(nome = "Pix novo")))
        val x = AplicadorDaSimulacao(real, sim, relogio).resumo(ficha)
        assertEquals(listOf("Conta “Pix novo” · edição"), x.feitos.map { it.texto })
        assertTrue(x.cartoes.isEmpty())
    }

    @Test fun `aplicar duas vezes grava uma vez so`(): Unit = runBlocking {
        s.compra(cartao, 300_000, 10, "Notebook")
        val ap = AplicadorDaSimulacao(real, sim, relogio)
        val gravados = ap.aplicar(ficha)
        assertTrue(gravados > 10)
        assertTrue(ap.jaAplicada(ficha))
        val depois = real.auditoriaDao().listarTodas()
        val numeros = numerosDe(real, relogio)
        assertEquals(0, ap.aplicar(ficha))
        assertEquals(depois, real.auditoriaDao().listarTodas())
        assertEquals(numeros, numerosDe(real, relogio))
        assertEquals(320_000L, real.carregarVisoes(relogio).credito.devido(cartao))
    }
}
