package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

/**
 * v0.11 (fase 2, portões 5.6): um "celular" e um "PC" fictícios, cada um com o seu banco, trocando
 * lotes por uma pasta comum. Valores fictícios.
 */
class SincronizacaoTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Uma pasta que pode "cair" (simula o Drive sem responder). */
    class PastaQueFalha(private val real: PastaDeSincronizacao) : PastaDeSincronizacao by real {
        var fora = false
        /** Arquivos que o "Drive deste aparelho" ainda não entregou (caminhos completos). */
        val escondidos = mutableSetOf<String>()
        override suspend fun listar(caminho: String) = real.listar(caminho).filter { "$caminho/$it" !in escondidos }
        override suspend fun ler(caminho: String) = if (caminho in escondidos) null else real.ler(caminho)
        override suspend fun gravar(caminho: String, bytes: ByteArray) {
            if (fora) error("sem conexão")
            real.gravar(caminho, bytes)
        }
    }

    private lateinit var raiz: File
    private lateinit var pasta: PastaQueFalha
    private lateinit var celular: NkPayBanco
    private lateinit var pc: NkPayBanco
    private lateinit var rc: RelogioDaSincronizacao
    private lateinit var rp: RelogioDaSincronizacao
    private lateinit var sc: Sincronizador
    private lateinit var sp: Sincronizador
    private lateinit var c: ServicosDoNucleo
    private lateinit var p: ServicosDoNucleo
    private var copiasNoPc = 0

    @Before fun montar() = runBlocking {
        raiz = tmp.newFolder("NKote-Sync")
        pasta = PastaQueFalha(PastaNoDisco(raiz))
        celular = AberturaDeBackup.bancoEmMemoria()
        rc = RelogioDaSincronizacao(RelogioDeTeste(prefixo = "c"))
        c = ServicosDoNucleo(celular, rc)
        CenarioFicticio.montar(c)
        sc = Sincronizador(celular, rc, pasta)
        val backup = BackupServico(celular, rc, "teste", tmp.newFolder("copias-c"), RegistroDeBackupEmMemoria())
        sc.ligar("celular") { backup.exportar(it, marcarComoUltimo = false) }

        val (info, bytes) = Sincronizador.baseMaisRecente(pasta)!!
        val arquivoBase = File(tmp.root, "base.nkote").apply { writeBytes(bytes) }
        pc = AberturaDeBackup.importarParaArquivo(arquivoBase, File(tmp.root, "pc/nkote.db"), tmp.newFolder("trabalho"))
        // O relógio do PC começa ATRASADO em relação ao do celular: a regra do max tem que segurar.
        rp = RelogioDaSincronizacao(RelogioDeTeste(t = 1_700_000_000_000L, prefixo = "p"))
        p = ServicosDoNucleo(pc, rp)
        sp = Sincronizador(pc, rp, pasta, copiaAntesDeAplicar = { copiasNoPc++ })
        sp.entrar(info)
        sp.prepararRelogio()
        sc.prepararRelogio()
    }

    @After fun fechar() { celular.close(); pc.close() }

    private suspend fun idDe(banco: NkPayBanco, descricao: String) = banco.sincronizacaoDao().movimentacoes().first { it.descricao == descricao && it.excluidoEm == null }.id
    private suspend fun conta(banco: NkPayBanco, nome: String) = banco.sincronizacaoDao().contas().first { it.nome == nome }.id
    private val dia = LocalDate.of(2026, 12, 1)

    private suspend fun <T : Any> conteudo(t: TabelaSincronizada<T>, b: NkPayBanco) = t.listar(b.sincronizacaoDao()).sortedBy(t.id).map { Json.encodeToString(t.serializador, it) }
    private suspend fun assertIguais() {
        for (t in TabelasSincronizadas.todas) assertEquals("tabela ${t.entidade}", conteudo(t, celular), conteudo(t, pc))
        val numerosC = Paridade.numeros(celular.carregarVisoes(rc), dia)
        val numerosP = Paridade.numeros(pc.carregarVisoes(rp), dia)
        assertEquals(numerosC, numerosP)
    }

    private suspend fun ok(r: Sincronizador.Resultado): Sincronizador.Resultado {
        assertEquals(r.mensagem, Sincronizador.Situacao.OK, r.situacao)
        return r
    }

    /** Alterações intercaladas nos dois aparelhos, inclusive no MESMO registro. */
    private suspend fun alteracoesNosDois() {
        val pixC = conta(celular, "Pix Banco")
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 1_000, pixC, null, null, "Feira no celular")))
        val salarioC = c.movimentacoes.buscar(idDe(celular, "Salário"))!!
        ok(c.movimentacoes.editar(salarioC.copy(valor = 251_000)))

        val pixP = conta(pc, "Pix Banco")
        ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 2_000, pixP, null, null, "Feira no PC")))
        val salarioP = p.movimentacoes.buscar(idDe(pc, "Salário"))!!
        ok(p.movimentacoes.editar(salarioP.copy(valor = 252_000, descricao = "Salário (PC)")))
        ok(p.movimentacoes.excluir(idDe(pc, "Almoço")))
        ok(p.contas.editar(p.contas.buscar(pixP)!!.copy(nome = "Pix Banco", cor = 0xFF22C55E)))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.ENTRADA, dia, 5_000, pixC, null, null, "Reembolso")))
    }

    @Test
    fun `os dois terminam identicos, em qualquer ordem e com repeticao`() = runBlocking {
        alteracoesNosDois()
        ok(sp.sincronizar())
        ok(sc.sincronizar())
        ok(sp.sincronizar())
        ok(sc.sincronizar())
        assertIguais()
        // O mais recente venceu no registro editado nos dois.
        val salario = pc.sincronizacaoDao().movimentacoes().first { it.descricao.startsWith("Salário") }
        val vencedor = if (salario.descricao == "Salário (PC)") 252_000L else 251_000L
        assertEquals(vencedor, salario.valorCentavos)
        // Mais alterações depois, na ordem contrária.
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 300, conta(celular, "Dinheiro"), null, null, "Café")))
        ok(p.movimentacoes.excluir(idDe(pc, "Feira no celular")))
        ok(sc.sincronizar()); ok(sc.sincronizar())
        ok(sp.sincronizar()); ok(sp.sincronizar())
        ok(sc.sincronizar())
        assertIguais()
        assertEquals("cópia antes do primeiro lote da sessão, uma vez só", 1, copiasNoPc)
    }

    @Test
    fun `aplicar o mesmo lote de novo nao duplica nada`() = runBlocking {
        alteracoesNosDois()
        ok(sc.sincronizar()); ok(sp.sincronizar()); ok(sc.sincronizar())
        val auditoriaAntes = pc.auditoriaDao().listarTodas().size
        val tabelasAntes = TabelasSincronizadas.todas.map { conteudo(it, pc) }
        // Esquece que já aplicou o celular e sincroniza de novo: tudo é relido.
        val celularId = celular.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        pc.estadoDaSincronizacaoDao().salvarDispositivo(SincDispositivoEntidade(celularId, 0, 0))
        val r = ok(sp.sincronizar())
        assertEquals(0, r.aplicados)
        assertEquals(auditoriaAntes, pc.auditoriaDao().listarTodas().size)
        assertEquals(tabelasAntes, TabelasSincronizadas.todas.map { conteudo(it, pc) })
    }

    @Test
    fun `o que veio de fora nao e reenviado`() = runBlocking {
        alteracoesNosDois()
        ok(sc.sincronizar()); ok(sp.sincronizar())
        val pcId = pc.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        val idsDoCelular = celular.auditoriaDao().listarTodas().filter { it.origemDispositivoId == null }.map { it.entidadeId }.toSet()
        val enviadosPeloPc = pasta.listar("lotes/$pcId").filter { Sincronizador.seqDoNome(it) != null }.flatMap { nome ->
            Json.decodeFromString(Lote.serializer(), pasta.ler("lotes/$pcId/$nome")!!.decodeToString()).alteracoes
        }
        val reenviados = enviadosPeloPc.filter { a -> a.id in idsDoCelular && a.tabela == Auditor.MOVIMENTACAO && a.registro.jsonObject["descricao"]?.toString()?.contains("Feira no celular") == true }
        assertEquals(emptyList<AlteracaoNoLote>(), reenviados)
        assertTrue(pc.auditoriaDao().listarTodas().any { it.origemDispositivoId != null })
    }

    @Test
    fun `lote truncado e ignorado e lido depois`() = runBlocking {
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 700, conta(celular, "Pix Banco"), null, null, "Lanche")))
        ok(sc.sincronizar())
        val celularId = celular.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        val arquivo = File(raiz, "lotes/$celularId/lote-000001.json")
        val inteiro = arquivo.readBytes()
        arquivo.writeBytes(inteiro.copyOf(inteiro.size / 2))
        val r = ok(sp.sincronizar())
        assertEquals(0, r.aplicados)
        assertNotNull(r.mensagem)
        assertTrue("nunca é apagado", arquivo.exists())
        arquivo.writeBytes(inteiro) // o Drive terminou de baixar
        assertTrue(ok(sp.sincronizar()).aplicados > 0)
        assertIguais()
    }

    @Test
    fun `lote do meio ainda nao entregue pelo Drive avisa e espera sem pular`() = runBlocking {
        val pix = conta(celular, "Pix Banco")
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 100, pix, null, null, "Primeiro")))
        ok(sc.sincronizar())
        assertEquals(null, ok(sp.sincronizar()).mensagem)
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 200, pix, null, null, "Segundo")))
        ok(sc.sincronizar())
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 300, pix, null, null, "Terceiro")))
        ok(sc.sincronizar())
        val celularId = celular.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        // O Drive do PC mostra o lote 3, mas ainda não entregou o 2.
        pasta.escondidos += Sincronizador.caminhoDoLote(celularId, 2)
        val r = ok(sp.sincronizar())
        assertEquals(0, r.aplicados)
        assertEquals("Faltam arquivos do celular; o Drive do PC ainda não os entregou.", r.mensagem)
        assertEquals(r.mensagem, pc.estadoDaSincronizacaoDao().buscar()!!.ultimaMensagem)
        assertEquals(1L, pc.estadoDaSincronizacaoDao().dispositivo(celularId)!!.ultimoSeqAplicado)
        assertTrue(pc.sincronizacaoDao().movimentacoes().none { it.descricao == "Segundo" || it.descricao == "Terceiro" })
        // Chegou: aplica o 2 e o 3, e o aviso some.
        pasta.escondidos.clear()
        val depois = ok(sp.sincronizar())
        assertEquals(null, depois.mensagem)
        assertEquals(3L, pc.estadoDaSincronizacaoDao().dispositivo(celularId)!!.ultimoSeqAplicado)
        assertIguais()
    }

    @Test
    fun `numero do lote pelo nome e texto do aviso`() {
        assertEquals(9L, Sincronizador.seqDoNome("lote-000009.json"))
        assertEquals(null, Sincronizador.seqDoNome("lote-000009.json.tmp"))
        assertEquals(null, Sincronizador.seqDoNome("LEIA-ME.txt"))
        assertEquals("Faltam arquivos do PC; o Drive do celular ainda não os entregou.", Sincronizador.faltamArquivos("pc-b67d9a02", "celular-1a2b3c4d"))
    }

    @Test
    fun `esquema mais novo pausa sem aplicar nem descartar`() = runBlocking {
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 700, conta(celular, "Pix Banco"), null, null, "Do futuro")))
        ok(sc.sincronizar())
        val celularId = celular.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        val arquivo = File(raiz, "lotes/$celularId/lote-000001.json")
        val original = arquivo.readText()
        val futuro = JsonObject(Json.parseToJsonElement(original).jsonObject + ("versaoBanco" to JsonPrimitive(NkPayBanco.VERSAO + 1)))
        arquivo.writeText(futuro.toString())
        val antes = TabelasSincronizadas.todas.map { conteudo(it, pc) }
        val r = sp.sincronizar()
        assertEquals(Sincronizador.Situacao.PAUSADA, r.situacao)
        assertEquals(antes, TabelasSincronizadas.todas.map { conteudo(it, pc) })
        assertEquals("PAUSADA", pc.estadoDaSincronizacaoDao().buscar()!!.ultimoResultado)
        assertEquals(futuro.toString(), arquivo.readText())
        arquivo.writeText(original) // atualizou o PC (aqui: o lote volta a ser da versão dele)
        ok(sp.sincronizar())
        assertIguais()
    }

    /** v0.12 (banco 12, ADR 0045): a hora vai e volta nos lotes, e a edição da hora também. */
    @Test
    fun `lote 12 para 12 leva a hora`() = runBlocking {
        val pix = conta(celular, "Pix Banco")
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 1_234, pix, null, null, "Café da manhã com hora", hora = LocalTime.of(7, 45))))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 4_321, pix, null, null, "Sem hora")))
        assertEquals(7 * 60 + 45, celular.sincronizacaoDao().movimentacoes().first { it.descricao == "Café da manhã com hora" }.hora)
        assertTrue(celular.auditoriaDao().listarTodas().any { it.depois?.contains("\"hora\":465") == true })
        ok(sc.sincronizar()); ok(sp.sincronizar())
        assertEquals(7 * 60 + 45, pc.sincronizacaoDao().movimentacoes().first { it.descricao == "Café da manhã com hora" }.hora)
        assertEquals(null, pc.sincronizacaoDao().movimentacoes().first { it.descricao == "Sem hora" }.hora)
        // O PC corrige a hora de uma e apaga a da outra; o celular recebe as duas mudanças.
        ok(p.movimentacoes.editar(p.movimentacoes.buscar(idDe(pc, "Café da manhã com hora"))!!.copy(hora = LocalTime.of(8, 5))))
        ok(p.movimentacoes.editar(p.movimentacoes.buscar(idDe(pc, "Sem hora"))!!.copy(hora = LocalTime.of(22, 0))))
        ok(sp.sincronizar()); ok(sc.sincronizar())
        assertEquals(LocalTime.of(8, 5), c.movimentacoes.buscar(idDe(celular, "Café da manhã com hora"))!!.hora)
        assertEquals(LocalTime.of(22, 0), c.movimentacoes.buscar(idDe(celular, "Sem hora"))!!.hora)
        assertIguais()
    }

    /** v0.12: um aparelho que ainda está na v0.11 (banco 11) pausa diante de um lote 12 e não perde nada. */
    @Test
    fun `aparelho no banco 11 pausa diante de um lote 12 sem perder nada`() = runBlocking {
        val pcNa11 = Sincronizador(pc, rp, pasta, versaoLocal = 11)
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 900, conta(celular, "Pix Banco"), null, null, "Lanche com hora", hora = LocalTime.of(15, 30))))
        ok(sc.sincronizar())
        val celularId = celular.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        val arquivo = File(raiz, "lotes/$celularId/lote-000001.json")
        assertEquals(12, Json.decodeFromString(Lote.serializer(), arquivo.readText()).versaoBanco)
        val antes = TabelasSincronizadas.todas.map { conteudo(it, pc) }
        val bytes = arquivo.readBytes()
        val r = pcNa11.sincronizar()
        assertEquals(Sincronizador.Situacao.PAUSADA, r.situacao)
        assertEquals(antes, TabelasSincronizadas.todas.map { conteudo(it, pc) })
        assertTrue("o lote continua na pasta, intacto", bytes.contentEquals(arquivo.readBytes()))
        assertEquals(0L, pc.estadoDaSincronizacaoDao().dispositivo(celularId)?.ultimoSeqAplicado ?: 0L)
        // Atualizou para a 12: aplica tudo, com a hora.
        ok(sp.sincronizar())
        assertEquals(15 * 60 + 30, pc.sincronizacaoDao().movimentacoes().first { it.descricao == "Lanche com hora" }.hora)
        assertIguais()
    }

    @Test
    fun `saldo negativo depois de sincronizar vira aviso sem perder nada`() = runBlocking {
        ok(sc.sincronizar()); ok(sp.sincronizar())
        val visao = celular.carregarVisoes(rc).financeira
        val din = conta(celular, "Dinheiro")
        val saldo = visao.saldo(din)
        assertTrue(saldo > 1_000)
        val gasto = saldo * 7 / 10
        // Sem internet, a mesma conta gasta nos dois aparelhos (cada um sozinho é permitido).
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, gasto, din, null, null, "Gasto no celular")))
        ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, gasto, din, null, null, "Gasto no PC")))
        ok(sc.sincronizar()); ok(sp.sincronizar())
        val r = ok(sc.sincronizar())
        assertIguais()
        assertEquals(listOf(din), r.avisos.map { it.contaId })
        assertEquals(saldo - 2 * gasto, r.avisos.single().saldo)
        assertEquals(r.avisos, Sincronizador.lerAvisos(celular.estadoDaSincronizacaoDao().buscar()))
        assertTrue(celular.sincronizacaoDao().movimentacoes().any { it.descricao == "Gasto no PC" })
        // A regra R1 continua valendo para lançamentos novos.
        assertTrue(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 1, din, null, null, "Mais um")) is Resultado.Falha)
    }

    @Test
    fun `pasta fora do ar grava o mesmo lote depois`() = runBlocking {
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 700, conta(celular, "Pix Banco"), null, null, "Sem rede")))
        pasta.fora = true
        assertEquals(Sincronizador.Situacao.FALHA, sc.sincronizar().situacao)
        pasta.fora = false
        ok(sc.sincronizar())
        ok(sp.sincronizar())
        assertIguais()
        val celularId = celular.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        // v0.13: ao lado dos lotes fica a presença do aparelho (as versões antigas a ignoram).
        assertEquals(listOf("lote-000001.json", Sincronizador.PRESENCA), pasta.listar("lotes/$celularId").sorted())
    }

    @Test
    fun `ligar ja cria a pasta dos lotes`() = runBlocking {
        assertTrue(File(raiz, "lotes/${Sincronizador.LEIA_ME}").isFile)
        ok(sp.sincronizar()) // o LEIA-ME não é confundido com um aparelho
        Unit
    }

    /**
     * v0.11.1 (o caso real do dono): o PC e o celular criaram "lotes" antes de o Drive juntar, e o
     * Drive guardou DUAS pastas (no PC a segunda aparece como "lotes (1)"). Cada um gravava na sua e
     * ninguém via nada. Agora os dois leem as duas, e nada é renomeado nem apagado.
     */
    @Test
    fun `duas pastas lotes criadas pelo Drive valem como uma so`() = runBlocking {
        File(raiz, "lotes").deleteRecursively() // como era antes do 0.11.1: ligar não criava a pasta
        ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 1_100, conta(pc, "Pix Banco"), null, null, "Despesa no PC")))
        ok(sp.sincronizar())
        // O Drive juntou as duas: a do PC virou "lotes (1)"; a do celular nasce como "lotes".
        assertTrue(File(raiz, "lotes").renameTo(File(raiz, "lotes (1)")))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.ENTRADA, dia, 2_200, conta(celular, "Pix Banco"), null, null, "Entrada no celular")))
        File(raiz, "lotes").mkdirs()

        assertEquals(1, ok(sc.sincronizar()).aplicados) // o celular lê o lote do PC em "lotes (1)"
        assertEquals(1, ok(sp.sincronizar()).aplicados) // o PC lê o do celular em "lotes"
        assertIguais()

        // O próximo lote do PC continua na pasta dele; nenhuma terceira pasta é criada.
        ok(p.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, 300, conta(pc, "Pix Banco"), null, null, "Outra no PC")))
        ok(sp.sincronizar())
        ok(sc.sincronizar())
        assertIguais()
        val pcId = pc.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        val arvore = raiz.walkTopDown().map { it.relativeTo(raiz).path }.sorted().joinToString("\n")
        assertEquals(arvore, listOf("lote-000001.json", "lote-000002.json", Sincronizador.PRESENCA), File(raiz, "lotes (1)/$pcId").list()!!.sorted())
        assertEquals(listOf("lotes", "lotes (1)", "base").sorted(), raiz.list()!!.sorted())
    }

    @Test
    fun `nomes de pasta iguais`() {
        assertTrue(mesmoNomeDePasta("lotes", "lotes"))
        assertTrue(mesmoNomeDePasta("lotes (1)", "lotes"))
        assertTrue(mesmoNomeDePasta("lotes (12)", "lotes"))
        assertTrue(!mesmoNomeDePasta("lotes ()", "lotes"))
        assertTrue(!mesmoNomeDePasta("lotes (a)", "lotes"))
        assertTrue(!mesmoNomeDePasta("lotes-velhos", "lotes"))
        assertTrue(!mesmoNomeDePasta("base", "lotes"))
    }
}
