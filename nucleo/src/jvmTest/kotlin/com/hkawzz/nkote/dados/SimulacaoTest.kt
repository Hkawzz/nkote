package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream

/**
 * v0.13 (item 5, ADR 0050): o modo simulação. O "app" e a "simulação" são dois bancos; as mudanças
 * voltam ao app no formato de lote, com conflito item por item. Valores e nomes fictícios.
 */
class SimulacaoTest {
    @get:Rule val tmp = TemporaryFolder()
    private val relogio = RelogioDaSincronizacao(RelogioDeTeste(prefixo = "sim"))
    private lateinit var real: NkPayBanco
    private lateinit var sim: NkPayBanco
    private lateinit var r: ServicosDoNucleo
    private lateinit var s: ServicosDoNucleo
    private lateinit var ficha: FichaDaSimulacao
    private lateinit var pix: String
    private lateinit var mercado: String

    private fun <T> ok(x: Resultado<T>): T = when (x) { is Resultado.Sucesso -> x.valor; is Resultado.Falha -> error(x.mensagem) }
    private suspend fun despesa(sv: ServicosDoNucleo, conta: String, valor: Long, descricao: String) =
        ok(sv.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, relogio.hoje(), valor, conta, null, null, descricao)))

    @Before fun montar(): Unit = runBlocking {
        real = AberturaDeBackup.bancoEmMemoria()
        r = ServicosDoNucleo(real, relogio)
        r.categorias.garantirCategoriasIniciais()
        pix = ok(r.contas.criar(Conta("", "Pix ficticio", Natureza.PROPRIO, null, 50_000, relogio.hoje())))
        mercado = despesa(r, pix, 1_200, "Mercado")
        // "Simular a partir dos números de agora": a cópia é um backup do app restaurado no banco da simulação.
        val bytes = ByteArrayOutputStream().also { BackupServico(real, relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria()).exportar(it, marcarComoUltimo = false) }.toByteArray()
        sim = AberturaDeBackup.bancoEmMemoria()
        val bs = BackupServico(sim, relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria())
        bs.restaurar(bs.ler(bytes.inputStream()))
        s = ServicosDoNucleo(sim, relogio)
        ficha = FichaDaSimulacao(origem = FichaDaSimulacao.ORIGEM_AGORA, criadaEm = relogio.agora(), posicaoInicial = sim.sincronizacaoDao().ultimaPosicaoDaAuditoria())
    }

    @After fun fechar() { real.close(); sim.close() }

    @Test fun `sem mudancas nao ha nada a salvar`(): Unit = runBlocking {
        assertTrue(AplicadorDaSimulacao(real, sim, relogio).itens(ficha).isEmpty())
        assertEquals(numerosDe(real, relogio), numerosDe(sim, relogio))
    }

    @Test fun `o que muda na simulacao nao toca o app ate salvar`(): Unit = runBlocking {
        despesa(s, pix, 30_000, "Notebook simulado")
        assertEquals(1, numerosDe(real, relogio).movimentacoes)
        assertEquals(2, numerosDe(sim, relogio).movimentacoes)
        assertEquals(50_000L - 1_200 - 30_000, numerosDe(sim, relogio).saldoTotal)
        assertEquals(50_000L - 1_200, numerosDe(real, relogio).saldoTotal)
    }

    @Test fun `salvar leva so as mudancas, como alteracoes locais que vao para o PC`(): Unit = runBlocking {
        despesa(s, pix, 30_000, "Notebook simulado")
        val reserva = ok(s.contas.criar(Conta("", "Reserva ficticia", Natureza.PROPRIO, null, 0, relogio.hoje())))
        val ap = AplicadorDaSimulacao(real, sim, relogio)
        val itens = ap.itens(ficha)
        assertEquals(2, itens.size)
        assertTrue(itens.none { it.conflito })
        // O formato é o do lote da pasta.
        val lote = ap.lote(ficha)
        assertTrue(lote.alteracoes.isNotEmpty())
        Sincronizador.json.decodeFromString(Lote.serializer(), Sincronizador.json.encodeToString(Lote.serializer(), lote))

        val antes = real.sincronizacaoDao().ultimaPosicaoDaAuditoria()
        assertEquals(2, ap.aplicar(ficha))
        assertEquals(numerosDe(sim, relogio), numerosDe(real, relogio))
        assertTrue(real.sincronizacaoDao().contas().any { it.id == reserva })
        // As auditorias novas são locais (sem origem): a sincronização as envia ao PC.
        val novas = real.sincronizacaoDao().auditoriaDesde(antes, 100).map { it.registro }
        assertEquals(2, novas.size)
        assertTrue(novas.all { it.origemDispositivoId == null && it.resumo.endsWith("(da simulação)") })
    }

    @Test fun `o mesmo registro mudado nos dois e conflito, e quem decide e o dono`(): Unit = runBlocking {
        // Na simulação, o Mercado vira 1.500; no app (ex.: o celular seguiu lançando de verdade), vira 1.300.
        val noApp = r.movimentacoes.buscar(mercado)!!
        ok(r.movimentacoes.editar(noApp.copy(valor = 1_300)))
        ok(s.movimentacoes.editar(s.movimentacoes.buscar(mercado)!!.copy(valor = 1_500)))
        despesa(s, pix, 99, "Café simulado")
        val ap = AplicadorDaSimulacao(real, sim, relogio)
        val itens = ap.itens(ficha)
        val doMercado = itens.single { it.id == mercado }
        assertTrue(doMercado.conflito)
        assertFalse(itens.single { it.id != mercado }.conflito)

        // O dono fica com o do app no Mercado; o café entra.
        assertEquals(1, ap.aplicar(ficha, ficarComOApp = setOf(doMercado.chave)))
        val movs = real.sincronizacaoDao().movimentacoes().associateBy { it.id }
        assertEquals(1_300L, movs.getValue(mercado).valorCentavos)
        assertTrue(movs.values.any { it.valorCentavos == 99L })
    }

    @Test fun `escolher a simulacao num conflito vence tambem no PC`(): Unit = runBlocking {
        ok(r.movimentacoes.editar(r.movimentacoes.buscar(mercado)!!.copy(valor = 1_300)))
        val doApp = real.sincronizacaoDao().movimentacoes().single { it.id == mercado }.atualizadoEm
        ok(s.movimentacoes.editar(s.movimentacoes.buscar(mercado)!!.copy(valor = 1_500)))
        AplicadorDaSimulacao(real, sim, relogio).aplicar(ficha)
        val gravado = real.sincronizacaoDao().movimentacoes().single { it.id == mercado }
        assertEquals(1_500L, gravado.valorCentavos)
        assertTrue("o atualizadoEm é o de agora, mais novo que o do app", gravado.atualizadoEm > doApp)
    }

    @Test fun `registro criado e editado na simulacao nao e conflito`(): Unit = runBlocking {
        val so = ok(s.contas.criar(Conta("", "Conta antiga ficticia", Natureza.PROPRIO, null, 10, relogio.hoje())))
        ok(s.contas.editar(s.contas.buscar(so)!!.copy(nome = "Conta antiga renomeada")))
        val itens = AplicadorDaSimulacao(real, sim, relogio).itens(ficha)
        // Criada na simulação: o app não tinha e não tem; sem conflito.
        assertFalse(itens.single { it.id == so }.conflito)
        assertNull(itens.single { it.id == so }.noApp)
    }
}
