package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.StatusObrigacao
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * v0.11 (portão da fase 2): um celular e um PC fictícios, do começo ao fim, pela pasta.
 * - O celular liga a sincronização (base na pasta).
 * - O PC importa a base para o banco próprio, num arquivo, como o app de PC faz.
 * - Os dois lançam, sem estar sincronizados, tudo o que o PC sabe fazer (partes 3 a 5).
 * - Sincronizam e terminam com os mesmos números: VisaoFinanceira, saldos, faturas, A pagar,
 *   caixinhas e Análises. Valores fictícios.
 */
class PontaAPontaTest {
    @get:Rule val tmp = TemporaryFolder()

    private suspend fun <T : Any> conteudo(t: TabelaSincronizada<T>, b: NkPayBanco) = t.listar(b.sincronizacaoDao()).sortedBy(t.id).map { Json.encodeToString(t.serializador, it) }

    @Test
    fun `celular e PC lancam pela pasta e terminam com os mesmos numeros`() = runBlocking {
        val pasta = PastaNoDisco(tmp.newFolder("NKote-Sync"))
        // Celular
        val rc = RelogioDaSincronizacao(RelogioDeTeste(prefixo = "c"))
        val celular = AberturaDeBackup.bancoEmMemoria()
        val c = ServicosDoNucleo(celular, rc)
        CenarioFicticio.montar(c)
        val sc = Sincronizador(celular, rc, pasta)
        val backupC = BackupServico(celular, rc, "teste", tmp.newFolder("copias-c"), RegistroDeBackupEmMemoria())
        sc.ligar("celular") { backupC.exportar(it, marcarComoUltimo = false) }

        // PC: importa a base para o banco no disco.
        val (info, bytes) = Sincronizador.baseMaisRecente(pasta)!!
        val copiaDaBase = File(tmp.root, "base.nkote").apply { writeBytes(bytes) }
        val arquivoPc = File(tmp.root, "pc/banco/nkote.db")
        var pc = AberturaDeBackup.importarParaArquivo(copiaDaBase, arquivoPc, tmp.newFolder("trabalho"))
        val rp = RelogioDaSincronizacao(RelogioDeTeste(prefixo = "p"))
        var p = ServicosDoNucleo(pc, rp)
        var sp = Sincronizador(pc, rp, pasta)
        sp.entrar(info)
        sp.prepararRelogio()
        sc.prepararRelogio()
        val hoje = rp.hoje()
        val v0 = pc.carregarVisoes(rp)
        val pix = v0.financeira.contas.first { it.nome == "Pix Banco" }.id
        val din = v0.financeira.contas.first { it.nome == "Dinheiro" }.id
        val cartao = v0.financeira.contas.first { it.nome == "Cartão" }.id
        val loja = v0.financeira.contas.first { it.nome == "Loja" }.id
        val viagem = v0.financeira.objetivos.objetivos.first { it.nome == "Viagem" }.id

        // ---- PC, parte 3: entrada, despesa, transferência; editar, excluir, desfazer.
        val salario = ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.ENTRADA, hoje, 180_000, pix, null, null, "Bico (PC)")))
        val feira = ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, hoje, 8_900, pix, null, null, "Feira (PC)")))
        ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.TRANSFERENCIA, hoje, 5_000, pix, din, null, "Saque (PC)")))
        ok(p.movimentacoes.editar(p.movimentacoes.buscar(feira)!!.copy(valor = 9_900)))
        ok(p.movimentacoes.excluir(salario))
        ok(p.movimentacoes.desfazerExclusao(salario))
        val engano = ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, hoje, 100, din, null, null, "Engano (PC)")))
        ok(p.movimentacoes.excluir(engano))

        // ---- PC, parte 4: pagar conta, fatura e parcela; guardar e retirar.
        val vp = pc.carregarVisoes(rp)
        val aPagar = vp.aPagar.obrigacoes.filter { it.contaCreditoId == null && it.emprestimoId == null }
            .map { it to vp.aPagar.situacao(it, hoje) }.first { (_, s) -> s.status != StatusObrigacao.QUITADA && s.restante > 0 }
        ok(p.pagamentos.pagar(aPagar.first.id, pix, hoje, aPagar.second.restante, null))
        val fatura = vp.credito.faturas(cartao, hoje).first { it.emAberto }
        ok(p.pagamentosCredito.pagarFatura(cartao, fatura.mes, pix, hoje, fatura.restante, null))
        ok(p.objetivos.guardar(viagem, pix, 7_000, hoje))
        ok(p.objetivos.retirar(viagem, pix, 2_000, hoje, pix))
        // v0.12 / PC 0.4.0 (item 3): editar a caixinha pelo PC (o mesmo serviço do celular).
        val objViagem = pc.carregarVisoes(rp).financeira.objetivos.objetivo(viagem)!!
        ok(p.objetivos.editar(objViagem.copy(nome = "Viagem à praia", meta = 900_000, icone = "aviao", cor = 0xFF4FC3F7)))

        // ---- PC, parte 5: compra no cartão e no crediário, parcelada com juros; pagar a 1ª parcela.
        ok(p.compras.registrar(NovaCompra(cartao, "Tênis (PC)", null, hoje, 40_000, 4, com.hkawzz.nkote.dominio.DatasDeCredito.primeiroVencimentoCartao(hoje, 5, 12))))
        val sofa = ok(p.compras.registrar(NovaCompra(loja, "Sofá (PC)", null, hoje, 120_000, 4, hoje.plusMonths(1), valorParcela = 33_000)))
        val primeira = pc.carregarVisoes(rp).credito.parcelasDaCompra(sofa).first()
        ok(p.pagamentosCredito.pagarParcela(primeira.id, pix, hoje, 33_000, null))

        // ---- Celular, ao mesmo tempo (sem ter recebido nada do PC).
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, hoje, 2_500, din, null, null, "Lanche (celular)")))
        val reserva = celular.carregarVisoes(rc).financeira.objetivos.objetivos.first { it.nome == "Reserva" }.id
        ok(c.objetivos.guardar(reserva, pix, 3_000, hoje))

        // Antes de sincronizar, os dois são diferentes.
        assertNotEquals(Paridade.numeros(celular.carregarVisoes(rc), hoje), Paridade.numeros(pc.carregarVisoes(rp), hoje))

        // ---- Sincroniza (o PC também fecha e reabre o banco no meio, como ao fechar o app).
        ok(sp.sincronizar()); ok(sc.sincronizar())
        pc.close()
        pc = AberturaDeBackup.bancoNoArquivo(arquivoPc)
        p = ServicosDoNucleo(pc, rp)
        sp = Sincronizador(pc, rp, pasta)
        sp.prepararRelogio()
        ok(sp.sincronizar()); ok(sc.sincronizar())

        for (t in TabelasSincronizadas.todas) assertEquals("tabela ${t.entidade}", conteudo(t, celular), conteudo(t, pc))
        val nc = Paridade.numeros(celular.carregarVisoes(rc), hoje)
        assertEquals(nc, Paridade.numeros(pc.carregarVisoes(rp), hoje))
        // O que o PC fez aparece no celular.
        val vc = celular.carregarVisoes(rc)
        assertTrue(vc.financeira.movimentacoes.any { it.descricao == "Feira (PC)" && it.valor == 9_900L })
        assertTrue(vc.financeira.movimentacoes.any { it.descricao == "Bico (PC)" })
        assertTrue(vc.financeira.movimentacoes.none { it.descricao == "Engano (PC)" })
        assertEquals(StatusObrigacao.QUITADA, vc.aPagar.situacao(vc.aPagar.obrigacao(aPagar.first.id)!!, hoje).status)
        assertEquals(12_000L, vc.credito.comprasDa(loja).first { it.descricao == "Sofá (PC)" }.juros)
        assertTrue(vc.credito.faturas(cartao, hoje).first { it.mes == fatura.mes }.restante <= 0)
        assertTrue(nc.keys.any { it.startsWith("analises:") })
        // A caixinha editada no PC chega igual no celular (nome, meta e aparência; a conta acompanha o nome).
        val editada = vc.financeira.objetivos.objetivo(viagem)!!
        assertEquals(listOf("Viagem à praia", 900_000L, "aviao", 0xFF4FC3F7), listOf(editada.nome, editada.meta, editada.icone, editada.cor))
        assertEquals("Viagem à praia", vc.financeira.conta(editada.contaCaixinhaId)?.nome)
        celular.close(); pc.close()
    }

    private fun ok(r: Sincronizador.Resultado) = assertEquals(r.mensagem, Sincronizador.Situacao.OK, r.situacao)
}
