package com.hkawzz.nkote.dados

import com.hkawzz.nkote.rascunhos.ArquivosDeRascunho
import com.hkawzz.nkote.rascunhos.CaixaDeTexto
import com.hkawzz.nkote.rascunhos.CartaoDeNumero
import com.hkawzz.nkote.rascunhos.LeituraDeRascunho
import com.hkawzz.nkote.rascunhos.NumerosDoApp
import com.hkawzz.nkote.rascunhos.Traco
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** v0.13 (item 8, ADR 0053): os rascunhos do celular vão dentro do backup e voltam ao restaurar. Dados fictícios. */
class RascunhosNoBackupTest {
    @get:Rule val tmp = TemporaryFolder()
    private val relogio = RelogioDaSincronizacao(RelogioDeTeste(prefixo = "rasc"))
    private lateinit var banco: NkPayBanco
    private lateinit var s: ServicosDoNucleo
    private lateinit var rascunhos: ArquivosDeRascunho
    private lateinit var backup: BackupServico

    @Before fun montar(): Unit = runBlocking {
        banco = AberturaDeBackup.bancoEmMemoria()
        s = ServicosDoNucleo(banco, relogio)
        CenarioFicticio.montar(s)
        rascunhos = ArquivosDeRascunho(tmp.newFolder("rascunhos"))
        backup = BackupServico(banco, relogio, "teste", tmp.newFolder(), RegistroDeBackupEmMemoria(), rascunhosParaBackup = { rascunhos.paraBackup() })
    }

    @After fun fechar() = banco.close()

    private fun entradas(bytes: ByteArray): List<String> = buildList {
        ZipInputStream(bytes.inputStream()).use { z -> while (true) add((z.nextEntry ?: break).name) }
    }

    private suspend fun exportar(incluir: Boolean) = ByteArrayOutputStream().also { backup.exportar(it, marcarComoUltimo = false, incluirRascunhos = incluir) }.toByteArray()

    @Test fun `o backup do dono leva os rascunhos e o restaurar os traz de volta`(): Unit = runBlocking {
        val r = rascunhos.novo("Contas de dezembro")
        val desenho = r.copy(itens = listOf(Traco("t1", listOf(1f, 2f, 3f, 4f), 0xFFFAFAFAL, 4f), CaixaDeTexto("c1", 10f, 20f, "100 + 50 = 150,00")))
        assertTrue(rascunhos.gravar(desenho))

        val bytes = exportar(incluir = true)
        assertTrue(entradas(bytes).contains("rascunhos/${r.id}.json"))
        val lido = backup.ler(bytes.inputStream())
        assertEquals(1, lido.manifesto.rascunhos)
        assertEquals(setOf("${r.id}.json"), lido.rascunhos.keys)

        // Num celular novo (pasta vazia), o rascunho volta igual.
        val outro = ArquivosDeRascunho(tmp.newFolder("celular-novo"))
        assertEquals(1, outro.restaurarDoBackup(lido.rascunhos))
        val voltou = (outro.ler(r.id) as LeituraDeRascunho.Ok).rascunho
        assertEquals(desenho.itens, voltou.itens)
        assertEquals("Contas de dezembro", voltou.nome)
    }

    @Test fun `copias de seguranca e sincronizacao nao levam os rascunhos`(): Unit = runBlocking {
        rascunhos.novo("Particular")
        val bytes = exportar(incluir = false)
        assertTrue(entradas(bytes).none { it.startsWith("rascunhos/") })
        assertEquals(0, backup.ler(bytes.inputStream()).manifesto.rascunhos)
    }

    @Test fun `o backup automatico leva os rascunhos`(): Unit = runBlocking {
        rascunhos.novo("Plano")
        val dir = tmp.newFolder("auto")
        val auto = BackupAutomaticoServico(banco, relogio, backup)
        assertTrue(auto.executar(ConferenciaDeBackupTest.PastaNoDisco(dir)))
        val arquivo = dir.listFiles()!!.single { it.name.endsWith(BackupServico.EXTENSAO) }
        assertEquals(1, backup.ler(arquivo.inputStream()).rascunhos.size)
    }

    @Test fun `restaurar guarda o rascunho daqui nas copias e ignora nomes estranhos e formatos novos`(): Unit = runBlocking {
        val r = rascunhos.novo("Meu")
        val antigo = r.copy(itens = listOf(CaixaDeTexto("x", 0f, 0f, "do backup")))
        val doBackup = mapOf(
            "${r.id}.json" to ArquivosDeRascunho.json.encodeToString(com.hkawzz.nkote.rascunhos.Rascunho.serializer(), antigo).toByteArray(),
            "novo.json" to """{"versao":99,"id":"novo","nome":"Futuro","criadoEm":1,"editadoEm":1}""".toByteArray(),
            "quebrado.json" to "isto não é json".toByteArray(),
        )
        assertEquals(1, rascunhos.restaurarDoBackup(doBackup))
        assertEquals("do backup", ((rascunhos.ler(r.id) as LeituraDeRascunho.Ok).rascunho.itens.single() as CaixaDeTexto).texto)
        assertTrue(File(rascunhos.pasta, "${r.id}.json.bak1").exists())
        assertEquals(listOf(r.id), rascunhos.listar().map { it.id })

        // Um ZIP com "../" no nome do rascunho: a entrada é deixada de fora.
        val zip = ByteArrayOutputStream().also { saida ->
            ZipInputStream(exportar(incluir = false).inputStream()).use { ent ->
                ZipOutputStream(saida).use { z ->
                    while (true) { val e = ent.nextEntry ?: break; z.putNextEntry(ZipEntry(e.name)); z.write(ent.readBytes()); z.closeEntry() }
                    z.putNextEntry(ZipEntry("rascunhos/../../fora.json")); z.write("{}".toByteArray()); z.closeEntry()
                }
            }
        }.toByteArray()
        assertTrue(backup.ler(zip.inputStream()).rascunhos.isEmpty())
    }

    @Test fun `os numeros do app saem das mesmas visoes e com as chaves do PC`(): Unit = runBlocking {
        val lista = NumerosDoApp.lista(banco.carregarVisoes(relogio), relogio.hoje())
        val chaves = lista.map { it.chave }
        assertTrue(chaves.containsAll(listOf("resumo.disponivel", "resumo.total", "apagar.falta", "emprestimos.devo", "mes.resultado")))
        assertEquals(chaves.size, chaves.toSet().size)
        // Um cartão com a chave de um número continua achando o valor de agora.
        val c = CartaoDeNumero("k", 0f, 0f, "resumo.disponivel", "Saldo disponível", 0)
        assertEquals(lista.first { it.chave == "resumo.disponivel" }.valor, NumerosDoApp.valorDe(c.chave, lista)?.valor)
    }
}
