package com.hkawzz.nkote.dados

import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * v0.13 (ADR 0047): ligar a sincronização em qualquer ordem, a tabela do item 2.2 e as três escolhas
 * do conflito. Um "PC" e um "celular" fictícios, cada um com o seu banco, pela mesma pasta. Valores fictícios.
 */
class LigarEmQualquerOrdemTest {
    @get:Rule val tmp = TemporaryFolder()

    /** Um aparelho de teste: banco, serviços, backup e sincronizador. */
    private inner class Aparelho(val nome: String, val pasta: PastaDeSincronizacao) {
        val relogio = RelogioDaSincronizacao(RelogioDeTeste(prefixo = nome))
        val banco = AberturaDeBackup.bancoEmMemoria()
        val s = ServicosDoNucleo(banco, relogio)
        val backup = BackupServico(banco, relogio, "teste", tmp.newFolder("copias-$nome"), RegistroDeBackupEmMemoria())
        val presencas = PresencasEmMemoria()
        val sinc = Sincronizador(banco, relogio, pasta, presencas = presencas)
        val trabalho: File = tmp.newFolder("trabalho-$nome")

        /** O que o app faz ao abrir: as categorias padrão (só se faltarem). */
        suspend fun abrirApp() {
            s.categorias.garantirCategoriasIniciais()
            s.categorias.aplicarAparenciaSugerida()
            s.categorias.garantirJurosRecebidos()
        }

        suspend fun avaliar() = sinc.avaliarAoLigar(nome, { AberturaDeBackup.bancoEmMemoria() }, trabalho)
        suspend fun publicar(motivo: String = MotivoDaBase.LIGAR) = sinc.ligar(nome, motivo) { backup.exportar(it, marcarComoUltimo = false) }
        suspend fun numeros() = Paridade.numeros(banco.carregarVisoes(relogio), relogio.hoje())
        suspend fun conta(nome: String) = banco.carregarVisoes(relogio).financeira.contas.first { it.nome == nome }.id
        suspend fun criarConta(nomeConta: String, saldo: Long) = ok(s.contas.criar(Conta("", nomeConta, Natureza.PROPRIO, null, saldo, relogio.hoje())))
        suspend fun despesa(contaId: String, valor: Long, descricao: String) =
            ok(s.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, relogio.hoje(), valor, contaId, null, null, descricao)))
    }

    private suspend fun <T : Any> conteudo(t: TabelaSincronizada<T>, b: NkPayBanco) = t.listar(b.sincronizacaoDao()).sortedBy(t.id).map { Json.encodeToString(t.serializador, it) }
    private suspend fun iguais(a: Aparelho, b: Aparelho) { for (t in TabelasSincronizadas.todas) assertEquals("tabela ${t.entidade}", conteudo(t, a.banco), conteudo(t, b.banco)) }
    private fun ok(r: Sincronizador.Resultado) = assertEquals(r.mensagem, Sincronizador.Situacao.OK, r.situacao)
    private fun arquivos(raiz: File) = raiz.walkTopDown().filter { it.isFile }.map { it.relativeTo(raiz).path to it.readBytes().toList() }.toMap()

    @Test
    fun `sem dados e so o padrao do app`() = runBlocking {
        val a = Aparelho("pc", PastaNoDisco(tmp.newFolder("p1")))
        assertFalse(ConteudoDoBanco.temDados(a.banco))
        a.abrirApp()
        assertFalse("categorias sugeridas e do sistema não contam", ConteudoDoBanco.temDados(a.banco))
        ok(a.s.categorias.criar("Pets"))
        assertTrue("uma categoria criada pelo dono já conta", ConteudoDoBanco.temDados(a.banco))
        val b = Aparelho("cel", PastaNoDisco(tmp.newFolder("p2")))
        b.abrirApp()
        b.criarConta("Pix", 1_000)
        assertTrue(ConteudoDoBanco.temDados(b.banco))
    }

    @Test
    fun `o PC publica a base e o celular sem dados importa sem perguntar`() = runBlocking {
        val raiz = tmp.newFolder("NKote-Sync")
        val pc = Aparelho("pc", PastaNoDisco(raiz))
        val cel = Aparelho("celular", PastaNoDisco(raiz))
        // O PC começou do zero e já lançou; o celular acabou de ser instalado.
        pc.abrirApp(); cel.abrirApp()
        val pix = pc.criarConta("Pix", 50_000)
        pc.despesa(pix, 1_200, "Pão")

        assertEquals(AoLigar.PastaVazia, pc.avaliar())
        val info = pc.publicar()
        assertEquals(MotivoDaBase.LIGAR, info.motivo)

        val aoLigar = cel.avaliar()
        assertTrue("sem dados: importa sem perguntar, veio $aoLigar", aoLigar is AoLigar.Importar)
        ok(cel.sinc.importarNoLugar((aoLigar as AoLigar.Importar).info, aoLigar.bytes, cel.backup, "celular"))
        iguais(pc, cel)

        // Os dois lançam e convergem (o caminho de sempre, agora com a base vinda do PC).
        cel.despesa(cel.conta("Pix"), 300, "Café (celular)")
        pc.despesa(pix, 700, "Feira (PC)")
        ok(pc.sinc.sincronizar()); ok(cel.sinc.sincronizar()); ok(pc.sinc.sincronizar())
        iguais(pc, cel)
        assertEquals(pc.numeros(), cel.numeros())
        // A abertura do celular depois da importação não cria categorias repetidas.
        cel.abrirApp()
        iguais(pc, cel)
    }

    @Test
    fun `o caminho de hoje continua - celular com base e PC sem dados importa`() = runBlocking {
        val raiz = tmp.newFolder("NKote-Sync")
        val cel = Aparelho("celular", PastaNoDisco(raiz))
        CenarioFicticio.montar(cel.s)
        assertEquals(AoLigar.PastaVazia, cel.avaliar())
        cel.publicar()
        val pc = Aparelho("pc", PastaNoDisco(raiz))
        val aoLigar = pc.avaliar() as AoLigar.Importar
        ok(pc.sinc.importarNoLugar(aoLigar.info, aoLigar.bytes, pc.backup, "pc"))
        iguais(pc, cel)
        assertEquals(cel.numeros(), pc.numeros())
    }

    /** Os dois com dados diferentes; o PC já está ligado na pasta e o celular vai ligar. */
    private suspend fun doisComDados(): Triple<File, Aparelho, Aparelho> {
        val raiz = tmp.newFolder("NKote-Sync")
        val pc = Aparelho("pc", PastaNoDisco(raiz))
        val cel = Aparelho("celular", PastaNoDisco(raiz))
        pc.abrirApp(); cel.abrirApp()
        val pixPc = pc.criarConta("Pix PC", 80_000)
        pc.despesa(pixPc, 2_000, "Luz (PC)")
        pc.despesa(pixPc, 3_000, "Água (PC)")
        pc.publicar()
        // Depois da base, o PC ainda lança e envia: o conflito tem de contar com os lotes também.
        pc.despesa(pixPc, 500, "Pão (PC)")
        ok(pc.sinc.sincronizar())
        val pixCel = cel.criarConta("Pix celular", 10_000)
        cel.despesa(pixCel, 100, "Bala (celular)")
        return Triple(raiz, pc, cel)
    }

    @Test
    fun `os dois com dados - conflito com os resumos certos e nada muda`() = runBlocking {
        val (raiz, pc, cel) = doisComDados()
        val antesPasta = arquivos(raiz)
        val antesCel = cel.numeros()
        val c = cel.avaliar() as AoLigar.Conflito
        assertEquals(1, c.daqui.movimentacoes)
        assertEquals(9_900L, c.daqui.saldoTotal)
        assertEquals("celular", c.daqui.aparelho)
        assertEquals("base + lotes do PC", 3, c.daPasta.movimentacoes)
        assertEquals(74_500L, c.daPasta.saldoTotal)
        assertTrue("quem mexeu por último foi o PC: ${c.daPasta.aparelho}", c.daPasta.aparelho.startsWith("pc-"))
        assertNotNull(c.daqui.ultimaAlteracao); assertNotNull(c.daPasta.ultimaAlteracao)
        // Avaliar só lê: a pasta e o celular ficam idênticos, e o celular continua desligado.
        assertEquals(antesPasta.keys, arquivos(raiz).keys)
        assertEquals(antesPasta, arquivos(raiz))
        assertEquals(antesCel, cel.numeros())
        assertNull(cel.banco.estadoDaSincronizacaoDao().buscar())
    }

    @Test
    fun `escolha - ficar com os da pasta (o PC)`() = runBlocking {
        val (raiz, pc, cel) = doisComDados()
        val antes = arquivos(raiz)
        val c = cel.avaliar() as AoLigar.Conflito
        // O celular guarda a cópia completa dos dados dele antes (o app faz isso; aqui, o arquivo).
        val copia = File(tmp.root, nomeAntesDaEscolha(cel.relogio.agora()))
        copia.outputStream().use { cel.backup.exportar(it, marcarComoUltimo = false) }
        ok(cel.sinc.importarNoLugar(c.info, c.bytes, cel.backup, "celular"))
        iguais(pc, cel)
        // A cópia tem os dados antigos do celular e restaura.
        val conferir = Aparelho("conferir", PastaVazia)
        conferir.backup.restaurar(conferir.backup.ler(copia.inputStream()))
        assertTrue(conferir.banco.carregarVisoes(conferir.relogio).financeira.movimentacoes.any { it.descricao == "Bala (celular)" })
        // Nada da pasta foi apagado nem editado.
        val depois = arquivos(raiz)
        for ((k, v) in antes) if (!k.endsWith(Sincronizador.PRESENCA)) assertEquals(k, v, depois[k])
        // E dali para a frente sincroniza normal.
        cel.despesa(cel.conta("Pix PC"), 50, "Chiclete (celular)")
        ok(cel.sinc.sincronizar()); ok(pc.sinc.sincronizar())
        iguais(pc, cel)
    }

    @Test
    fun `escolha - ficar com os deste aparelho (o celular) e o PC recomeca so quando confirma`() = runBlocking {
        val (raiz, pc, cel) = doisComDados()
        val antes = arquivos(raiz)
        cel.avaliar() as AoLigar.Conflito
        val nova = cel.publicar(MotivoDaBase.ESCOLHA)
        // O PC vê a base nova, com o motivo, e continua na anterior até o dono confirmar.
        val vista = pc.sinc.baseNovaNaPasta()
        assertEquals(nova.baseId, vista?.baseId)
        assertEquals(MotivoDaBase.ESCOLHA, vista?.motivo)
        pc.despesa(pc.conta("Pix PC"), 900, "Gás (PC, na base antiga)")
        ok(pc.sinc.sincronizar()); ok(cel.sinc.sincronizar())
        assertTrue("o lote da base antiga não entra no celular", cel.banco.carregarVisoes(cel.relogio).financeira.movimentacoes.none { it.descricao.startsWith("Gás") })
        // O dono confirma no PC: ele importa a base nova (com as cópias feitas antes pelo app).
        val (info, bytes) = Sincronizador.baseMaisRecente(pc.pasta)!!
        ok(pc.sinc.importarNoLugar(info, bytes, pc.backup, "pc"))
        iguais(pc, cel)
        assertNull(pc.sinc.baseNovaNaPasta())
        val depois = arquivos(raiz)
        for ((k, v) in antes) if (!k.endsWith(Sincronizador.PRESENCA)) assertEquals("nada apagado nem editado: $k", v, depois[k])
    }

    @Test
    fun `escolha - comecar do zero nos dois`() = runBlocking {
        val (raiz, pc, cel) = doisComDados()
        val antes = arquivos(raiz)
        cel.avaliar() as AoLigar.Conflito
        // O celular guarda a cópia, zera, recria o padrão e publica a base vazia.
        cel.backup.zerar()
        cel.abrirApp()
        assertFalse(ConteudoDoBanco.temDados(cel.banco))
        val zero = cel.publicar(MotivoDaBase.ZERO)
        // O PC só vê a faixa: os dados dele ficam até ele confirmar.
        assertEquals(MotivoDaBase.ZERO, pc.sinc.baseNovaNaPasta()?.motivo)
        assertTrue(ConteudoDoBanco.temDados(pc.banco))
        val (info, bytes) = Sincronizador.baseMaisRecente(pc.pasta)!!
        assertEquals(zero.baseId, info.baseId)
        ok(pc.sinc.importarNoLugar(info, bytes, pc.backup, "pc"))
        assertFalse(ConteudoDoBanco.temDados(pc.banco))
        iguais(pc, cel)
        val depois = arquivos(raiz)
        for ((k, v) in antes) if (!k.endsWith(Sincronizador.PRESENCA)) assertEquals(k, v, depois[k])
    }

    @Test
    fun `desligar e ligar de novo com os mesmos dados nao pergunta`() = runBlocking {
        val raiz = tmp.newFolder("NKote-Sync")
        val cel = Aparelho("celular", PastaNoDisco(raiz))
        CenarioFicticio.montar(cel.s)
        cel.publicar()
        ok(cel.sinc.sincronizar())
        cel.sinc.desligar()
        assertNull(cel.banco.estadoDaSincronizacaoDao().buscar())
        val r = cel.avaliar()
        assertTrue("veio $r", r is AoLigar.JaIguais)
        cel.sinc.entrar((r as AoLigar.JaIguais).info, "celular")
        ok(cel.sinc.sincronizar())
        // Desligado e com uma alteração nova: aí já é diferente, e pergunta.
        cel.sinc.desligar()
        cel.despesa(cel.conta("Pix Banco"), 10, "Depois de desligar")
        assertTrue(cel.avaliar() is AoLigar.Conflito)
    }

    @Test
    fun `base ainda chegando nao vale como pasta vazia`() = runBlocking {
        val raiz = tmp.newFolder("NKote-Sync")
        val cel = Aparelho("celular", PastaNoDisco(raiz))
        cel.abrirApp()
        cel.publicar()
        // Simula o Drive do outro aparelho: a ficha chegou, o .nkote ainda não.
        val outra = tmp.newFolder("outra")
        File(raiz, "base").copyRecursively(File(outra, "base"))
        File(outra, "base").listFiles()!!.filter { it.name.endsWith(".nkote") }.forEach { it.delete() }
        val pc = Aparelho("pc", PastaNoDisco(outra))
        try { pc.avaliar(); fail("devia recusar") } catch (_: BaseIncompleta) {}
    }

    @Test
    fun `presenca - gravada na propria pasta, lida pelo outro e nunca tratada como lote`() = runBlocking {
        val raiz = tmp.newFolder("NKote-Sync")
        val gravacoes = mutableListOf<String>()
        val contando = object : PastaDeSincronizacao by PastaNoDisco(raiz) {
            override suspend fun gravar(caminho: String, bytes: ByteArray) { gravacoes += caminho; PastaNoDisco(raiz).gravar(caminho, bytes) }
        }
        val cel = Aparelho("celular", contando)
        CenarioFicticio.montar(cel.s)
        val info = cel.publicar()
        val pc = Aparelho("pc", PastaNoDisco(raiz))
        val imp = pc.avaliar() as AoLigar.Importar
        ok(pc.sinc.importarNoLugar(imp.info, imp.bytes, pc.backup, "pc"))
        cel.despesa(cel.conta("Pix Banco"), 1_000, "Lanche")
        ok(cel.sinc.sincronizar())
        val idCel = cel.banco.estadoDaSincronizacaoDao().buscar()!!.dispositivoId
        assertTrue(File(raiz, "lotes/$idCel/${Sincronizador.PRESENCA}").isFile)
        // O PC lê a presença do celular junto com os lotes, sem reclamar de arquivo estranho.
        val r = pc.sinc.sincronizar()
        ok(r); assertNull(r.mensagem)
        val doCel = pc.presencas.ler().single()
        assertEquals(idCel, doCel.dispositivoId)
        assertEquals(info.baseId, doCel.baseId)
        assertEquals(1L, doCel.ultimoSeqEnviado)
        // E o celular vê que o PC já aplicou o lote 1 dele.
        ok(cel.sinc.sincronizar())
        assertEquals(1L, cel.presencas.ler().single().aplicados[idCel])
        assertNull(Sincronizador.seqDoNome(Sincronizador.PRESENCA))
        // Sem nada novo, não regrava a presença a cada sincronização.
        gravacoes.clear()
        ok(cel.sinc.sincronizar()); ok(cel.sinc.sincronizar())
        assertTrue("regravou: $gravacoes", gravacoes.none { it.endsWith(Sincronizador.PRESENCA) })
    }

    @Test
    fun `importar no lugar mantem as notificacoes deste aparelho`() = runBlocking {
        val raiz = tmp.newFolder("NKote-Sync")
        val pc = Aparelho("pc", PastaNoDisco(raiz))
        pc.abrirApp()
        pc.criarConta("Pix", 1_000)
        pc.publicar()
        val cel = Aparelho("celular", PastaNoDisco(raiz))
        cel.abrirApp()
        cel.banco.configuracaoNotificacoesDao().salvar(ConfiguracaoNotificacoesEntidade(ConfiguracaoNotificacoesEntidade.UNICA, "Titular de teste", 1))
        val imp = cel.avaliar() as AoLigar.Importar
        ok(cel.sinc.importarNoLugar(imp.info, imp.bytes, cel.backup, "celular"))
        assertEquals("Titular de teste", cel.banco.configuracaoNotificacoesDao().buscar()?.titular)
    }

    private object PastaVazia : PastaDeSincronizacao {
        override suspend fun listar(caminho: String) = emptyList<String>()
        override suspend fun ler(caminho: String): ByteArray? = null
        override suspend fun gravar(caminho: String, bytes: ByteArray) = error("sem pasta")
    }
}
