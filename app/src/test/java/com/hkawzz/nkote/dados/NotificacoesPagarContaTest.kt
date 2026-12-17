package com.hkawzz.nkote.dados

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dominio.BancoNotificacao
import com.hkawzz.nkote.dominio.ClassificacaoDiferenca
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.ContaFixa
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * v0.12 (item 4, só a versão pessoal na tela; ADR 0046): aprovar uma saída como o pagamento de
 * uma conta em aberto, e o histórico do sino (ignorar → histórico → trazer de volta). Valores fictícios.
 */
@RunWith(AndroidJUnit4::class)
class NotificacoesPagarContaTest {
    private lateinit var banco: NkPayBanco
    private lateinit var c: AppContainer
    private lateinit var brad: String
    private val relogio = RelogioFalso()
    private val s get() = c.notificacoes
    // 01/12/2026 às 10:00 (horário do aparelho).
    private val quando = LocalDate.of(2026, 12, 1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun <T> ok(r: Resultado<T>): T = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }

    @Before
    fun abrir() = runBlocking {
        banco = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).allowMainThreadQueries().build()
        c = AppContainer(banco, relogio)
        c.categorias.garantirCategoriasIniciais()
        brad = ok(c.contas.criar(Conta("", "Bradesco", Natureza.PROPRIO, null, 100_000, LocalDate.of(2026, 11, 1))))
        s.salvarBanco(BancoNotificacao.BRADESCO, true, brad, null, null)
    }

    @After fun fechar() = banco.close()

    private suspend fun pix(valor: String, para: String = "Loja Exemplo", id: String = "1"): String {
        assertEquals(Recebimento.PRE_REGISTRO, s.receber("com.bradesco", id, "Pix enviado", "Você enviou um Pix de R$ $valor pra $para", quando))
        return s.observarPendentes().first().first().id
    }

    private suspend fun movs() = banco.backupDao().movimentacoes().filter { it.excluidoEm == null }

    @Test
    fun `aprovar como pagamento de fatura vira transferencia e a fatura fica paga`() = runBlocking {
        val cartao = ok(c.contas.criar(Conta("", "Cartão Exemplo", Natureza.CARTAO, null, 0, LocalDate.of(2026, 9, 1), limite = 500_000, diaFechamento = 5, diaVencimento = 12)))
        ok(c.compras.registrar(NovaCompra(cartao, "Fone", null, LocalDate.of(2026, 11, 3), 30_000, 1, LocalDate.of(2026, 11, 12))))
        val id = pix("300,00", "Cartão Exemplo")
        val opcoes = s.contasEmAberto(id)
        val fatura = opcoes.first()
        assertEquals(TipoContaEmAberto.FATURA, fatura.tipo)
        assertEquals(30_000L, fatura.restante)
        val despesasAntes = movs().count { it.tipo == TipoMovimentacao.DESPESA.name }

        val movId = ok(s.aprovarComoPagamento(id, fatura, null))
        val t = banco.movimentacaoDao().buscar(movId)!!
        assertEquals(TipoMovimentacao.TRANSFERENCIA.name, t.tipo)
        assertEquals(brad, t.contaId); assertEquals(cartao, t.contaDestinoId)
        assertEquals(30_000L, t.valorCentavos)
        assertEquals("2026-12-01", t.data); assertEquals(10 * 60, t.hora)
        assertEquals("nenhuma despesa nova", despesasAntes, movs().count { it.tipo == TipoMovimentacao.DESPESA.name })
        val v = banco.carregarVisoes(relogio)
        assertEquals(StatusObrigacao.QUITADA, v.credito.fatura(cartao, YearMonth.of(2026, 11), relogio.hoje())!!.status)
        assertEquals(0L, v.credito.devido(cartao))
        val p = banco.preRegistroDao().buscar(id)!!
        assertEquals(StatusPreRegistro.APROVADO.name, p.status); assertEquals(movId, p.movimentacaoId)
        assertTrue(s.observarPendentes().first().isEmpty())
    }

    @Test
    fun `aprovar como pagamento de conta fixa paga a conta com uma despesa so`() = runBlocking {
        val luz = ok(c.contasFixas.criar(ContaFixa("", "Luz", 10_000, 10)))
        ok(c.obrigacoes.lancarFixas(YearMonth.of(2026, 12), listOf(luz)))
        ok(c.obrigacoes.criarAvulsa(com.hkawzz.nkote.dominio.Obrigacao("", com.hkawzz.nkote.dominio.OrigemObrigacao.AVULSA, "Conserto", 25_000, LocalDate.of(2026, 12, 20), YearMonth.of(2026, 12))))
        val id = pix("100,00", "Companhia de Luz")
        val opcoes = s.contasEmAberto(id)
        assertEquals("valor igual primeiro", "Luz", opcoes.first().descricao)
        assertTrue(opcoes.any { it.descricao == "Conserto" })
        val antes = movs().size
        val saldoAntes = banco.carregarVisoes(relogio).financeira.saldo(brad)

        val movId = ok(s.aprovarComoPagamento(id, opcoes.first(), null))
        val depois = movs()
        assertEquals("uma movimentação só", antes + 1, depois.size)
        val m = depois.single { it.id == movId }
        assertEquals(TipoMovimentacao.DESPESA.name, m.tipo); assertEquals(10_000L, m.valorCentavos); assertEquals(10 * 60, m.hora)
        val v = banco.carregarVisoes(relogio)
        assertEquals(saldoAntes - 10_000, v.financeira.saldo(brad))
        assertEquals(StatusObrigacao.QUITADA, v.aPagar.doMes(YearMonth.of(2026, 12), relogio.hoje()).single { it.obrigacao.descricao == "Luz" }.status)
        // Aprovar de novo não acontece: o pré-registro já foi tratado.
        assertTrue(s.aprovarComoPagamento(id, opcoes.first(), null) is Resultado.Falha)
        assertEquals(antes + 1, movs().size)
    }

    @Test
    fun `valor diferente pede a natureza da diferenca`() = runBlocking {
        val luz = ok(c.contasFixas.criar(ContaFixa("", "Água", 8_000, 10)))
        ok(c.obrigacoes.lancarFixas(YearMonth.of(2026, 12), listOf(luz)))
        val id = pix("85,00", "Companhia de Água")
        val agua = s.contasEmAberto(id).first { it.descricao == "Água" }
        val antes = movs().size
        val falha = s.aprovarComoPagamento(id, agua, null)
        assertTrue(falha is Resultado.Falha && falha.mensagem.startsWith("Diga o que é a diferença"))
        assertEquals("nada gravado", antes, movs().size)
        ok(s.aprovarComoPagamento(id, agua, ClassificacaoDiferenca.MULTA))
        // Principal + encargo (a regra do pagamento com multa), nada além disso.
        assertEquals(antes + 2, movs().size)
        assertEquals(StatusObrigacao.QUITADA, banco.carregarVisoes(relogio).aPagar.doMes(YearMonth.of(2026, 12), relogio.hoje()).single { it.obrigacao.descricao == "Água" }.status)
    }

    @Test
    fun `ignorar vai para o historico e trazer de volta devolve as pendentes sem duplicar`() = runBlocking {
        val id = pix("12,34")
        ok(s.ignorar(id))
        assertTrue(s.observarPendentes().first().isEmpty())
        val historico = s.observarHistorico().first()
        assertEquals(listOf(id), historico.map { it.id })
        assertEquals(StatusPreRegistro.IGNORADO.name, historico.single().status)
        assertEquals("Pix enviado — Você enviou um Pix de R$ 12,34 pra Loja Exemplo", s.textoDe(historico.single()))
        // A mesma notificação chegando de novo não vira outro pré-registro.
        assertEquals(Recebimento.REPETIDA, s.receber("com.bradesco", "1", "Pix enviado", "Você enviou um Pix de R$ 12,34 pra Loja Exemplo", quando))

        ok(s.trazerDeVolta(id))
        assertEquals(listOf(id), s.observarPendentes().first().map { it.id })
        assertTrue(s.observarHistorico().first().isEmpty())
        assertTrue("só a ignorada volta", s.trazerDeVolta(id) is Resultado.Falha)
        assertTrue(banco.auditoriaDao().listarTodas().any { it.resumo.contains("trazido de volta") })

        val movId = ok(s.aprovar(id))
        val aprovada = s.observarHistorico().first().single()
        assertEquals(StatusPreRegistro.APROVADO.name, aprovada.status)
        assertEquals("atalho para a movimentação criada", movId, aprovada.movimentacaoId)
        assertTrue(s.trazerDeVolta(id) is Resultado.Falha)
    }
}
