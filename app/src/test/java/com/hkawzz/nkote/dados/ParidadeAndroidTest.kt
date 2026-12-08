package com.hkawzz.nkote.dados

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hkawzz.nkote.AppContainer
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * v0.10 (etapa A, ADR 0039), lado ANDROID da paridade: monta um banco fictício pelos serviços,
 * exporta em `.nkote` e grava os números esperados. O lado JVM (`:nucleo`, ParidadeJvmTest)
 * abre o mesmo arquivo e confere que dá os mesmos números. Valores fictícios.
 */
@RunWith(AndroidJUnit4::class)
class ParidadeAndroidTest {
    private lateinit var banco: NkPayBanco
    private lateinit var c: AppContainer
    private val relogio = RelogioFalso()

    @Before fun abrir() {
        banco = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), NkPayBanco::class.java).allowMainThreadQueries().build()
        c = AppContainer(banco, relogio)
    }

    @After fun fechar() = banco.close()

    private fun <T> ok(r: Resultado<T>): T = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }

    @Test
    fun `gera o banco de paridade e os numeros esperados`() = runBlocking {
        val hoje = relogio.hoje()
        c.categorias.garantirCategoriasIniciais()
        val ali = c.categorias.observar().first().first { it.nome == "Alimentação" }.id
        val pix = ok(c.contas.criar(Conta("", "Pix", Natureza.PROPRIO, null, 300_000, LocalDate.of(2026, 9, 1))))
        val din = ok(c.contas.criar(Conta("", "Dinheiro", Natureza.PROPRIO, null, 40_000, LocalDate.of(2026, 9, 1), icone = "dinheiro")))
        ok(c.contas.criar(Conta("", "VA", Natureza.BENEFICIO, TipoBeneficio.VA, 60_000, LocalDate.of(2026, 9, 1))))
        val cartao = ok(c.contas.criar(Conta("", "Cartão", Natureza.CARTAO, null, 0, LocalDate.of(2026, 9, 1), limite = 500_000, diaFechamento = 5, diaVencimento = 12)))
        val loja = ok(c.contas.criar(Conta("", "Loja", Natureza.CREDIARIO, null, 0, LocalDate.of(2026, 9, 1), diaVencimento = 20)))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.ENTRADA, LocalDate.of(2026, 11, 5), 250_000, pix, null, null, "Salário")))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, LocalDate.of(2026, 11, 8), 12_345, pix, null, ali, "Mercado")))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.TRANSFERENCIA, LocalDate.of(2026, 11, 9), 10_000, pix, din, null, "Saque")))
        ok(c.compras.registrar(NovaCompra(cartao, "Fone", ali, LocalDate.of(2026, 10, 3), 30_000, 12, LocalDate.of(2026, 10, 12), valorParcela = 4_550)))
        ok(c.pagamentosCredito.pagarFatura(cartao, YearMonth.of(2026, 10), pix, LocalDate.of(2026, 10, 12), 4_550, null))
        ok(c.compras.registrar(NovaCompra(loja, "Sofá", null, LocalDate.of(2026, 10, 1), 20_000, 2, LocalDate.of(2026, 11, 20))))
        val fixa = ok(c.contasFixas.criar(ContaFixa("", "Luz", 10_000, 10)))
        ok(c.obrigacoes.lancarFixas(YearMonth.of(2026, 12), listOf(fixa)))
        ok(c.obrigacoes.criarAvulsa(Obrigacao("", OrigemObrigacao.AVULSA, "Conserto", 25_000, LocalDate.of(2026, 11, 15), YearMonth.of(2026, 11))))
        ok(c.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.RECEBIDO, null, "Banco Exemplo", "Pessoal", null, 100_000, LocalDate.of(2026, 10, 1), pix, listOf(LocalDate.of(2026, 11, 10) to 55_000, LocalDate.of(2026, 12, 10) to 55_000))))
        ok(c.emprestimos.registrar(NovoEmprestimo(TipoEmprestimo.CONCEDIDO, null, "Fulano", "Ajuda", null, 20_000, LocalDate.of(2026, 11, 2), pix, listOf(LocalDate.of(2026, 12, 2) to 22_000))))
        val fone = ok(c.objetivos.criar(Objetivo("", "Viagem", meta = 100_000)))
        ok(c.objetivos.guardar(fone, din, 20_000, LocalDate.of(2026, 11, 20)))
        ok(c.objetivos.guardar(fone, pix, 30_000, LocalDate.of(2026, 11, 21)))
        ok(c.objetivos.rendimento(fone, 300, LocalDate.of(2026, 11, 30)))
        ok(c.objetivos.moverEntrePartes(fone, din, pix, 10_000, LocalDate.of(2026, 11, 30)))

        val pasta = File(System.getProperty("paridade.pasta") ?: "build/paridade").apply { mkdirs() }
        val backup = BackupServico(banco, relogio, "paridade", File(pasta, "copias"), RegistroDeBackupEmMemoria())
        File(pasta, "paridade.nkote").outputStream().use { backup.exportar(it) }
        val esperado = Paridade.numeros(banco.carregarVisoes(relogio), hoje) + ("hoje" to hoje.toString())
        File(pasta, "paridade-esperado.json").writeText(Json.encodeToString(esperado))
        assertTrue(esperado.size > 20)
    }
}
