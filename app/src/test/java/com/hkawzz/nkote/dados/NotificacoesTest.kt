package com.hkawzz.nkote.dados

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dominio.Analises
import com.hkawzz.nkote.dominio.BancoNotificacao
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.NotificacoesBancos
import com.hkawzz.nkote.dominio.Periodo
import com.hkawzz.nkote.dominio.Saldos
import com.hkawzz.nkote.dominio.SentidoNotificacao
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * v0.9 (item 10, ADR 0037): leitura das notificações do Mercado Pago e do Bradesco e os
 * pré-registros. Formatos reais (coletados pelo dono), com NOMES E VALORES FICTÍCIOS.
 */
@RunWith(AndroidJUnit4::class)
class NotificacoesTest {
    private val titular = "Maria da Silva" // fictício
    private val mp = "com.mercadopago.wallet"
    private val brad = "com.bradesco"

    // ---------------------------------------------------------------- parser (Kotlin puro)

    @Test
    fun `modelos do Bradesco - pra e para, milhar, titular com acentos e maiusculas diferentes`() {
        val r = NotificacoesBancos.ler(BancoNotificacao.BRADESCO, "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano de Tal", titular)!!
        assertEquals(SentidoNotificacao.ENTRADA, r.sentido); assertEquals(356L, r.valor); assertEquals("Fulano de Tal", r.contraparte)
        val e = NotificacoesBancos.ler(BancoNotificacao.BRADESCO, "Pix enviado", "Você enviou um Pix de R$ 1.234,56 pra Loja Exemplo", titular)!!
        assertEquals(SentidoNotificacao.SAIDA, e.sentido); assertEquals(123_456L, e.valor)
        assertEquals(SentidoNotificacao.SAIDA, NotificacoesBancos.ler(BancoNotificacao.BRADESCO, "Pix enviado", "Você enviou um Pix de R$ 10,00 para Loja Exemplo", titular)!!.sentido)
        // Para si mesmo (nome com outra caixa, sem acento e espaços a mais) → movimento entre contas próprias.
        val p = NotificacoesBancos.ler(BancoNotificacao.BRADESCO, "Pix enviado", "Você enviou um Pix de R$ 103,56 pra MARIA  DA SÍLVA", titular)!!
        assertEquals(SentidoNotificacao.SAIDA_PROPRIA, p.sentido)
        assertEquals(SentidoNotificacao.ENTRADA_PROPRIA, NotificacoesBancos.ler(BancoNotificacao.BRADESCO, "Pix recebido", "Você recebeu um Pix de R$ 5,00 de Maria Da Silva", titular)!!.sentido)
        // Título errado, banco errado ou valor inválido: não reconhecida.
        assertNull(NotificacoesBancos.ler(BancoNotificacao.BRADESCO, "Promoção", "Você recebeu um Pix de R$ 3,56 de Fulano", titular))
        assertNull(NotificacoesBancos.ler(BancoNotificacao.MERCADO_PAGO, "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano", titular))
    }

    @Test
    fun `modelos do Mercado Pago - valor no titulo e deposito sempre proprio`() {
        val r = NotificacoesBancos.ler(BancoNotificacao.MERCADO_PAGO, "Você recebeu R$ 0,01", "O valor que Fulano de Tal te transferiu via Pix já está rendendo.", titular)!!
        assertEquals(SentidoNotificacao.ENTRADA, r.sentido); assertEquals(1L, r.valor); assertEquals("Fulano de Tal", r.contraparte)
        val d = NotificacoesBancos.ler(BancoNotificacao.MERCADO_PAGO, "Seu dinheiro já está disponível", "Você depositou R$ 103,56 via Pix e o valor já está rendendo na sua conta.", null)!!
        assertEquals(SentidoNotificacao.ENTRADA_PROPRIA, d.sentido); assertEquals(10_356L, d.valor)
        assertEquals(12_345_678L, NotificacoesBancos.centavos("123.456,78"))
        assertNull(NotificacoesBancos.centavos("12,3"))
        assertEquals(4_990L, NotificacoesBancos.primeiroValor("Compra aprovada de R$ 49,90 em Loja"))
    }

    // ---------------------------------------------------------------- serviço (banco em memória)

    private lateinit var banco: NkPayBanco
    private lateinit var c: AppContainer
    private lateinit var contaBrad: String
    private lateinit var contaMp: String
    private val s get() = c.notificacoes
    private val base = LocalDate.of(2026, 12, 1).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before
    fun abrir() = runBlocking {
        banco = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).allowMainThreadQueries().build()
        c = AppContainer(banco, RelogioFalso())
        c.categorias.garantirCategoriasIniciais()
        contaBrad = (c.contas.criar(Conta("", "Bradesco", Natureza.PROPRIO, null, 50_000, LocalDate.of(2026, 11, 1))) as Resultado.Sucesso).valor
        contaMp = (c.contas.criar(Conta("", "Mercado Pago", Natureza.PROPRIO, null, 0, LocalDate.of(2026, 11, 1))) as Resultado.Sucesso).valor
        s.salvarTitular(titular)
        s.salvarBanco(BancoNotificacao.BRADESCO, true, contaBrad, null, null)
        s.salvarBanco(BancoNotificacao.MERCADO_PAGO, true, contaMp, null, null)
    }

    @After fun fechar() = banco.close()

    private fun movs() = runBlocking { banco.backupDao().movimentacoes() }.filter { it.excluidoEm == null }
    private fun saldos() = Saldos.saldosPorConta(runBlocking { banco.backupDao().contas() }.map { it.paraDominio() }, movs().map { it.paraDominio() })

    @Test
    fun `pacote fora da lista ou banco desligado - nada gravado`() = runBlocking {
        assertEquals(Recebimento.DESCARTADA, s.receber("com.outro.app", "1", "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano", base))
        s.salvarBanco(BancoNotificacao.BRADESCO, false, contaBrad, null, null)
        assertEquals(Recebimento.DESCARTADA, s.receber(brad, "1", "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano", base))
        assertEquals(0, banco.backupDao().preRegistros().size)
        assertEquals(0, runBlocking { banco.naoReconhecidaDao().contarChave("x") })
        // Pacote corrigido no campo avançado.
        s.salvarBanco(BancoNotificacao.BRADESCO, true, contaBrad, null, "com.bradesco.outro")
        assertEquals(Recebimento.PRE_REGISTRO, s.receber("com.bradesco.outro", "1", "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano", base))
    }

    @Test
    fun `pre-registro nao mexe no saldo, repetida conta uma vez e aprovar cria o tipo certo`() = runBlocking {
        val antes = saldos()
        assertEquals(Recebimento.PRE_REGISTRO, s.receber(brad, "7", "Pix enviado", "Você enviou um Pix de R$ 20,00 pra Padaria Exemplo", base))
        assertEquals(Recebimento.REPETIDA, s.receber(brad, "7", "Pix enviado", "Você enviou um Pix de R$ 20,00 pra Padaria Exemplo", base))
        assertEquals(antes, saldos())
        val p = banco.preRegistroDao().pendentes().single()
        assertEquals("DESPESA", p.tipoSugerido); assertEquals(contaBrad, p.contaOrigemId); assertEquals("Padaria Exemplo", p.descricao)
        val movId = (s.aprovar(p.id) as Resultado.Sucesso).valor
        assertEquals(TipoMovimentacao.DESPESA.name, banco.movimentacaoDao().buscar(movId)!!.tipo)
        assertEquals(antes.getValue(contaBrad) - 2_000, saldos()[contaBrad])
        assertTrue(banco.preRegistroDao().pendentes().isEmpty())
        assertTrue(banco.auditoriaDao().listarTodas().any { it.entidade == Auditor.PRE_REGISTRO && it.resumo.contains("aprovado") })
        // Categoria sugerida pelo histórico (a da última com a mesma descrição).
        val ali = c.categorias.observar().first().first { it.nome == "Alimentação" }.id
        c.movimentacoes.editar(banco.movimentacaoDao().buscar(movId)!!.paraDominio().copy(categoriaId = ali))
        s.receber(brad, "8", "Pix enviado", "Você enviou um Pix de R$ 15,00 pra padaria exemplo", base + 60_000)
        assertEquals(ali, banco.preRegistroDao().pendentes().single().categoriaId)
    }

    @Test
    fun `aprovar respeita o saldo, ignorar e conciliar nao criam movimentacao`() = runBlocking {
        s.receber(brad, "1", "Pix enviado", "Você enviou um Pix de R$ 900,00 pra Loja Exemplo", base)
        val p = banco.preRegistroDao().pendentes().single()
        assertTrue(s.aprovar(p.id) is Resultado.Falha) // Bradesco tem R$ 500,00: sem saldo negativo
        assertEquals("PENDENTE", banco.preRegistroDao().buscar(p.id)!!.status)
        val n = movs().size
        assertEquals(Unit, (s.ignorar(p.id) as Resultado.Sucesso).valor)
        assertEquals(n, movs().size)
        // Já lançado à mão: aparece em "Já lançado?" e a conciliação não cria nada.
        c.movimentacoes.criar(com.hkawzz.nkote.dominio.Movimentacao("", TipoMovimentacao.ENTRADA, LocalDate.of(2026, 11, 30), 356, contaBrad, null, null, "Fulano"))
        s.receber(brad, "2", "Pix recebido", "Você recebeu um Pix de R$ 3,56 de Fulano de Tal", base)
        val q = banco.preRegistroDao().pendentes().single()
        val ja = s.possiveisLancados(q.id)
        assertEquals(1, ja.size)
        val antes = movs().size
        s.conciliar(q.id, ja.single().id)
        assertEquals(antes, movs().size)
        assertEquals("CONCILIADO", banco.preRegistroDao().buscar(q.id)!!.status)
    }

    @Test
    fun `pareamento Bradesco para Mercado Pago nas duas ordens vira uma transferencia`() = runBlocking {
        // Saída primeiro (caso real de referência, com valores fictícios).
        s.receber(brad, "1", "Pix enviado", "Você enviou um Pix de R$ 103,56 pra Maria da Silva", base)
        assertEquals(Recebimento.PAREADA, s.receber(mp, "2", "Seu dinheiro já está disponível", "Você depositou R$ 103,56 via Pix e o valor já está rendendo na sua conta.", base + 30_000))
        val t = banco.preRegistroDao().pendentes().single()
        assertEquals("TRANSFERENCIA", t.tipoSugerido); assertEquals(contaBrad, t.contaOrigemId); assertEquals(contaMp, t.contaDestinoId)
        s.aprovar(t.id)
        // Transferência não entra em gastos nem em entradas.
        val totais = Analises.totais(movs().map { it.paraDominio() }, Periodo(YearMonth.of(2026, 12), YearMonth.of(2026, 12)))
        assertEquals(0L, totais.entradas); assertEquals(0L, totais.despesas)
        assertEquals(10_356L, saldos()[contaMp])

        // Entrada primeiro, saída depois (9 minutos): também pareia.
        s.receber(mp, "3", "Seu dinheiro já está disponível", "Você depositou R$ 50,00 via Pix e o valor já está rendendo na sua conta.", base + 3_600_000)
        assertEquals(Recebimento.PAREADA, s.receber(brad, "4", "Pix enviado", "Você enviou um Pix de R$ 50,00 pra Maria da Silva", base + 3_600_000 + 9 * 60_000))
        val u = banco.preRegistroDao().pendentes().single()
        assertEquals(contaBrad, u.contaOrigemId); assertEquals(contaMp, u.contaDestinoId)
    }

    @Test
    fun `fora da janela ou com valor diferente nao pareia`() = runBlocking {
        s.receber(brad, "1", "Pix enviado", "Você enviou um Pix de R$ 10,00 pra Maria da Silva", base)
        assertEquals(Recebimento.PRE_REGISTRO, s.receber(mp, "2", "Seu dinheiro já está disponível", "Você depositou R$ 10,00 via Pix e o valor já está rendendo.", base + 11 * 60_000))
        assertEquals(Recebimento.PRE_REGISTRO, s.receber(mp, "3", "Seu dinheiro já está disponível", "Você depositou R$ 10,01 via Pix e o valor já está rendendo.", base + 60_000))
        val ps = banco.preRegistroDao().pendentes()
        assertEquals(3, ps.size)
        // Sem par: saída para o titular = transferência com destino a escolher; "depositou" = origem a escolher.
        assertTrue(ps.any { it.tipoSugerido == "TRANSFERENCIA" && it.contaOrigemId == contaBrad && it.contaDestinoId == null })
        assertTrue(ps.any { it.tipoSugerido == "TRANSFERENCIA" && it.contaOrigemId == null && it.contaDestinoId == contaMp })
        assertTrue(s.aprovar(ps.first { it.contaDestinoId == null }.id) is Resultado.Falha) // precisa escolher o destino
    }

    @Test
    fun `nao reconhecidas ficam guardadas, sem saldo nem backup, no maximo 200`() = runBlocking {
        assertEquals(Recebimento.NAO_RECONHECIDA, s.receber(brad, "1", "Compra aprovada", "Compra de R$ 49,90 em Loja Exemplo", base))
        assertEquals(0, banco.backupDao().preRegistros().size)
        for (i in 2..205) s.receber(brad, "$i", "Aviso", "Texto $i", base + i)
        assertEquals(200, banco.naoReconhecidaDao().contarTodas())
        // Elas não vão no backup: o DadosBackup não tem esse campo.
        assertTrue(DadosBackup::class.java.declaredFields.none { it.name.contains("naoReconhecid", ignoreCase = true) })
    }
}
