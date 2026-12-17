package com.hkawzz.nkote.versao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hkawzz.nkote.AppContainer
import com.hkawzz.nkote.dados.AoLigar
import com.hkawzz.nkote.dados.ArquivoDeBackup
import com.hkawzz.nkote.dados.BackupServico
import com.hkawzz.nkote.dados.MotivoDaBase
import com.hkawzz.nkote.dados.NkPayBanco
import com.hkawzz.nkote.dados.PastaDeBackup
import com.hkawzz.nkote.dados.PastaDeSincronizacao
import com.hkawzz.nkote.dados.RegistroDeBackupEmMemoria
import com.hkawzz.nkote.dados.RelogioDaSincronizacao
import com.hkawzz.nkote.dados.RelogioDoSistema
import com.hkawzz.nkote.dados.Resultado
import com.hkawzz.nkote.dados.Sincronizador
import com.hkawzz.nkote.dominio.Conta
import com.hkawzz.nkote.dominio.Movimentacao
import com.hkawzz.nkote.dominio.Natureza
import com.hkawzz.nkote.dominio.TipoMovimentacao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * v0.13 (item 2, ADR 0047): ligar no celular em qualquer ordem, com um "PC" de mentira numa pasta
 * na memória (nunca a pasta real). Nomes e valores fictícios.
 */
@RunWith(AndroidJUnit4::class)
class LigarNoCelularTest {
    @get:Rule val tmp = TemporaryFolder()

    /** A pasta da sincronização na memória (caminhos com "/"). */
    class PastaNaMemoria : PastaDeSincronizacao {
        val arquivos = ConcurrentHashMap<String, ByteArray>()
        override suspend fun listar(caminho: String): List<String> {
            val prefixo = caminho.trimEnd('/') + "/"
            return arquivos.keys.filter { it.startsWith(prefixo) }.map { it.removePrefix(prefixo).substringBefore('/') }.distinct().sorted()
        }
        override suspend fun ler(caminho: String) = arquivos[caminho]
        override suspend fun gravar(caminho: String, bytes: ByteArray) { arquivos[caminho] = bytes }
    }

    /** A pasta do backup automático na memória. */
    class BackupNaMemoria : PastaDeBackup {
        val arquivos = mutableMapOf<String, ByteArrayOutputStream>()
        override fun listar() = arquivos.keys.map { ArquivoDeBackup(it, it) }
        override fun criar(nome: String): OutputStream = ByteArrayOutputStream().also { arquivos[nome] = it }
        override fun apagar(arquivo: ArquivoDeBackup) { arquivos.remove(arquivo.id) }
    }

    private val contexto = ApplicationProvider.getApplicationContext<Context>()
    private val bancos = mutableListOf<NkPayBanco>()
    private lateinit var pasta: PastaNaMemoria
    private lateinit var backup: BackupNaMemoria
    private lateinit var cel: AppContainer
    private lateinit var pc: AppContainer
    private lateinit var sPc: Sincronizador
    private val dia = LocalDate.of(2026, 12, 1)

    private fun novoBanco() = Room.inMemoryDatabaseBuilder(contexto, NkPayBanco::class.java).build().also { bancos += it }
    private fun <T> ok(r: Resultado<T>): T = when (r) { is Resultado.Sucesso -> r.valor; is Resultado.Falha -> error(r.mensagem) }

    private suspend fun lancar(c: AppContainer, conta: String, valor: Long) {
        val id = ok(c.contas.criar(Conta("", conta, Natureza.PROPRIO, null, 50_000, dia)))
        ok(c.movimentacoes.criar(Movimentacao("", TipoMovimentacao.DESPESA, dia, valor, id, null, null, "Despesa ficticia")))
    }

    private fun ligador(c: AppContainer = cel): LigarNoCelular =
        LigarNoCelular(contexto, c, Sincronizador(c.banco, c.relogio, pasta), pasta, pastaDoBackup = { backup }, bancoTemporario = ::novoBanco)

    @Before fun montar(): Unit = runBlocking {
        pasta = PastaNaMemoria()
        backup = BackupNaMemoria()
        cel = AppContainer(novoBanco(), RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder())
        pc = AppContainer(novoBanco(), RelogioDaSincronizacao(RelogioDoSistema), pastaCopias = tmp.newFolder())
        for (c in listOf(cel, pc)) c.categorias.garantirCategoriasIniciais()
        sPc = Sincronizador(pc.banco, pc.relogio, pasta)
    }

    @After fun fechar() = bancos.forEach { it.close() }

    /** O "PC" liga primeiro, com os dados dele. */
    private suspend fun pcLigaComDados() {
        lancar(pc, "Conta do PC ficticia", 990)
        sPc.ligar("pc") { BackupServico(pc.banco, pc.relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria()).exportar(it, marcarComoUltimo = false) }
        sPc.sincronizar()
    }

    private fun copiaDaPasta() = pasta.arquivos.mapValues { it.value.toList() }

    private fun semAsDoCelular(antes: Map<String, List<Byte>>, depois: Map<String, List<Byte>>) =
        antes.forEach { (k, v) -> assertEquals("o arquivo $k da pasta mudou", v, depois[k]) }

    @Test fun `pasta vazia o celular publica`(): Unit = runBlocking {
        lancar(cel, "Conta do celular ficticia", 1_234)
        val l = ligador()
        assertEquals(AoLigar.PastaVazia, l.avaliar())
        assertEquals(Sincronizador.Situacao.OK, l.publicar().situacao)
        assertTrue(Sincronizador.fichas(pasta).single().dispositivoId.startsWith("celular-"))
    }

    @Test fun `celular sem dados recebe os do PC sem perguntar`(): Unit = runBlocking {
        pcLigaComDados()
        val l = ligador()
        val a = l.avaliar()
        assertTrue("esperava importar, veio $a", a is AoLigar.Importar)
        a as AoLigar.Importar
        assertEquals(Sincronizador.Situacao.OK, l.importar(a.info, a.bytes).situacao)
        assertEquals(1, cel.banco.sincronizacaoDao().movimentacoes().size)
    }

    @Test fun `conflito e ficar com os do PC guarda a copia antes e nao mexe na pasta`(): Unit = runBlocking {
        pcLigaComDados()
        lancar(cel, "Conta do celular ficticia", 1_234)
        lancar(cel, "Outra conta do celular ficticia", 55)
        val l = ligador()
        val a = l.avaliar()
        assertTrue("esperava conflito, veio $a", a is AoLigar.Conflito)
        a as AoLigar.Conflito
        assertEquals(2, a.daqui.movimentacoes)
        assertEquals(1, a.daPasta.movimentacoes)
        assertTrue(a.daPasta.aparelho.startsWith("pc-"))
        val antes = copiaDaPasta()

        val (onde, r) = l.ficarComOsDaPasta(a.info, a.bytes)
        assertEquals(Sincronizador.Situacao.OK, r.situacao)
        val nome = backup.arquivos.keys.single()
        assertTrue(nome.startsWith("antes-da-escolha-") && nome.endsWith(".nkote"))
        assertTrue(onde.contains(nome))
        // A cópia tem os dados de antes, inteiros.
        val lida = cel.backup.ler(backup.arquivos.getValue(nome).toByteArray().inputStream())
        assertEquals(2, lida.manifesto.movimentacoes)
        // Agora o celular tem os do PC, e nada do que já estava na pasta mudou.
        val movs = cel.banco.sincronizacaoDao().movimentacoes()
        assertEquals(listOf(990L), movs.map { it.valorCentavos })
        semAsDoCelular(antes, copiaDaPasta())
    }

    @Test fun `ficar com os do celular publica com o motivo e o PC so troca quando confirmar`(): Unit = runBlocking {
        pcLigaComDados()
        lancar(cel, "Conta do celular ficticia", 1_234)
        val l = ligador()
        assertTrue(l.avaliar() is AoLigar.Conflito)
        val antes = copiaDaPasta()
        l.publicar(MotivoDaBase.ESCOLHA)
        semAsDoCelular(antes, copiaDaPasta())
        val nova = sPc.baseNovaNaPasta()
        assertNotNull(nova)
        assertEquals(MotivoDaBase.ESCOLHA, nova!!.motivo)
        // O PC continua com os dados dele até confirmar.
        assertEquals(listOf(990L), pc.banco.sincronizacaoDao().movimentacoes().map { it.valorCentavos })
        assertTrue("quem ganhou não precisa de cópia", backup.arquivos.isEmpty())
    }

    @Test fun `comecar do zero nos dois zera o celular, recria as categorias e avisa o PC`(): Unit = runBlocking {
        pcLigaComDados()
        lancar(cel, "Conta do celular ficticia", 1_234)
        val l = ligador()
        assertTrue(l.avaliar() is AoLigar.Conflito)
        val (onde, r) = l.comecarDoZero()
        assertEquals(Sincronizador.Situacao.OK, r.situacao)
        assertTrue(onde.startsWith("antes-da-escolha-"))
        assertTrue(cel.banco.sincronizacaoDao().movimentacoes().isEmpty())
        assertTrue(cel.banco.sincronizacaoDao().contas().isEmpty())
        assertTrue("as categorias do app voltam", cel.banco.sincronizacaoDao().categorias().isNotEmpty())
        assertEquals(MotivoDaBase.ZERO, sPc.baseNovaNaPasta()?.motivo)
    }

    @Test fun `aceitar a base nova do PC troca os dados do celular depois de guardar`(): Unit = runBlocking {
        // O celular ligou primeiro; depois o PC ficou com os dados dele (escolha).
        lancar(cel, "Conta do celular ficticia", 1_234)
        val sCel = Sincronizador(cel.banco, cel.relogio, pasta)
        val l = LigarNoCelular(contexto, cel, sCel, pasta, pastaDoBackup = { backup }, bancoTemporario = ::novoBanco)
        l.publicar()
        lancar(pc, "Conta do PC ficticia", 990)
        sPc.ligar("pc", MotivoDaBase.ESCOLHA) { BackupServico(pc.banco, pc.relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria()).exportar(it, marcarComoUltimo = false) }
        assertEquals(MotivoDaBase.ESCOLHA, sCel.baseNovaNaPasta()?.motivo)
        val (onde, r) = l.aceitarBaseNova()
        assertEquals(Sincronizador.Situacao.OK, r.situacao)
        assertTrue(onde.startsWith("antes-da-escolha-"))
        assertEquals(listOf(990L), cel.banco.sincronizacaoDao().movimentacoes().map { it.valorCentavos })
        assertEquals(null, sCel.baseNovaNaPasta())
    }
}
